import gzip
import hashlib
import json
import os
import re
import time
from datetime import datetime, timezone
from typing import Any, Dict, List, Optional

import boto3
import firebase_admin
from botocore.config import Config
from fastapi import Depends, FastAPI, Header, HTTPException, Query, status
from fastapi.middleware.cors import CORSMiddleware
from firebase_admin import auth as fb_auth, credentials, firestore
from google import genai
from google.genai import types as genai_types
from pydantic import BaseModel

CANONICAL_SUBJECTS = {
    "itihas",
    "bhugol",
    "kala_sanskriti",
    "rajvyavastha",
    "arthvyavastha",
    "samanya_gyan",
}

SUBJECT_ALIASES = {
    "history": "itihas",
    "itihas": "itihas",
    "geography": "bhugol",
    "bhugol": "bhugol",
    "art_culture": "kala_sanskriti",
    "art_and_culture": "kala_sanskriti",
    "kala_sanskriti": "kala_sanskriti",
    "polity": "rajvyavastha",
    "rajvyavastha": "rajvyavastha",
    "economy": "arthvyavastha",
    "economics": "arthvyavastha",
    "arthvyavastha": "arthvyavastha",
    "general_knowledge": "samanya_gyan",
    "gk": "samanya_gyan",
    "samanya_gyan": "samanya_gyan",
}

FIRESTORE_BATCH_LIMIT = 450

_db_client = None
_genai_client = None


def utc_iso() -> str:
    return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def normalize_subject_id(raw: Optional[str]) -> Optional[str]:
    if not raw:
        return None
    key = raw.strip().lower().replace("-", "_").replace(" ", "_")
    resolved = SUBJECT_ALIASES.get(key, key)
    return resolved if resolved in CANONICAL_SUBJECTS else None


def stem_sha256(text: str) -> str:
    normalized = re.sub(r"\s+", " ", (text or "").strip().lower())
    return hashlib.sha256(normalized.encode("utf-8")).hexdigest()


def ensure_firebase_initialized() -> None:
    if not firebase_admin._apps:
        cred_path = os.getenv("GOOGLE_APPLICATION_CREDENTIALS")
        if cred_path and os.path.exists(cred_path):
            cred = credentials.Certificate(cred_path)
            firebase_admin.initialize_app(cred)
        else:
            firebase_admin.initialize_app()


def get_db():
    global _db_client
    if _db_client is None:
        ensure_firebase_initialized()
        _db_client = firestore.client()
    return _db_client


def get_genai_client():
    global _genai_client
    api_key = (os.getenv("GEMINI_API_KEY") or "").strip()
    if not api_key:
        return None
    if _genai_client is None:
        _genai_client = genai.Client(api_key=api_key)
    return _genai_client


def get_r2_client():
    endpoint = (os.getenv("R2_ENDPOINT_URL") or "").strip()
    access_key = (os.getenv("R2_ACCESS_KEY_ID") or "").strip()
    secret_key = (os.getenv("R2_SECRET_ACCESS_KEY") or "").strip()
    if endpoint and access_key and secret_key:
        return boto3.client(
            "s3",
            endpoint_url=endpoint,
            aws_access_key_id=access_key,
            aws_secret_access_key=secret_key,
            config=Config(signature_version="s3v4"),
        )
    return None


app = FastAPI(title="VIJETA Cloud Run API", version="1.1.0")

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)


async def verify_firebase_token(
    authorization: Optional[str] = Header(None),
) -> Dict[str, Any]:
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Missing or invalid Authorization Bearer token",
        )
    token = authorization.split(" ", 1)[1].strip()
    if not token:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Empty Authorization Bearer token",
        )
    try:
        ensure_firebase_initialized()
        return fb_auth.verify_id_token(token)
    except Exception as exc:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail=f"Invalid Firebase token: {exc}",
        )


async def verify_admin(
    user: Dict[str, Any] = Depends(verify_firebase_token),
) -> Dict[str, Any]:
    if user.get("admin") is True:
        return user
    bootstrap_raw = os.getenv("ADMIN_BOOTSTRAP_EMAILS", "")
    bootstrap_emails = {
        e.strip().lower() for e in bootstrap_raw.split(",") if e.strip()
    }
    user_email = str(user.get("email") or "").strip().lower()
    if user_email and user.get("email_verified") is True and user_email in bootstrap_emails:
        return user
    raise HTTPException(
        status_code=status.HTTP_403_FORBIDDEN,
        detail="Admin privileges required (custom claim admin=true)",
    )


class ImportPayload(BaseModel, extra="allow"):
    subjectId: str
    items: List[Dict[str, Any]]
    confirm: Optional[bool] = False


class ContentEditPayload(BaseModel, extra="allow"):
    questionHi: Optional[str] = None
    questionEn: Optional[str] = None
    optionsHi: Optional[List[str]] = None
    optionsEn: Optional[List[str]] = None
    correctIndex: Optional[int] = None
    explanationHi: Optional[str] = None
    explanationEn: Optional[str] = None
    topicHi: Optional[str] = None


class QuizSubmitPayload(BaseModel):
    attemptId: str
    subjectId: str
    topicHi: str
    correctCount: int
    incorrectCount: int
    skippedCount: int
    timeConsumedSeconds: int
    answers: Dict[str, int]
    mistakes: List[Dict[str, Any]] = []
    positiveMarks: float = 2.0
    negativeMarks: float = 2.0 / 3.0


class GroundedGeneratePayload(BaseModel):
    subjectId: str
    topicHi: str
    count: int = 5
    useWebSearch: bool = True


def _commit_in_chunks(db, writes: List[tuple[Any, Dict[str, Any]]]) -> None:
    for i in range(0, len(writes), FIRESTORE_BATCH_LIMIT):
        chunk = writes[i : i + FIRESTORE_BATCH_LIMIT]
        batch = db.batch()
        for doc_ref, data in chunk:
            batch.set(doc_ref, data, merge=True)
        batch.commit()


@app.get("/v1/manifest")
def get_manifest():
    db = get_db()
    doc_ref = db.collection("system").document("manifest")
    doc = doc_ref.get()
    if doc.exists:
        return doc.to_dict()
    return {
        "manifestVersion": 1,
        "updatedAt": utc_iso(),
        "packs": {},
    }


@app.post("/v1/admin/import")
def admin_import(
    payload: ImportPayload,
    admin: Dict[str, Any] = Depends(verify_admin),
):
    norm_subject = normalize_subject_id(payload.subjectId)
    if not norm_subject:
        raise HTTPException(
            status_code=400, detail=f"Invalid subjectId: {payload.subjectId}"
        )

    db = get_db()
    master_ref = (
        db.collection("master_content").document(norm_subject).collection("items")
    )
    existing_docs = {doc.id: (doc.to_dict() or {}) for doc in master_ref.stream()}
    existing_stems = {
        stem_sha256(
            d.get("questionHi")
            or d.get("question_hi")
            or d.get("titleHi")
            or d.get("frontHi")
            or d.get("front")
            or ""
        ): doc_id
        for doc_id, d in existing_docs.items()
    }

    new_items: List[Dict[str, Any]] = []
    updated_items: List[Dict[str, Any]] = []
    duplicates: List[Dict[str, Any]] = []
    invalid_items: List[Dict[str, Any]] = []

    for raw_item in payload.items:
        item = dict(raw_item)
        primary_text = (
            item.get("questionHi")
            or item.get("question_hi")
            or item.get("titleHi")
            or item.get("title_hi")
            or item.get("frontHi")
            or item.get("front_hi")
            or item.get("front")
            or ""
        )
        if not str(primary_text).strip():
            invalid_items.append(item)
            continue

        item["subjectId"] = norm_subject
        item_id = item.get("id") or stem_sha256(str(primary_text))[:16]
        item["id"] = item_id
        item_stem = stem_sha256(str(primary_text))

        dup_existing_id = existing_stems.get(item_stem)
        if dup_existing_id and dup_existing_id != item_id:
            duplicates.append({"incoming": item, "existingId": dup_existing_id})
            continue

        if item_id in existing_docs:
            updated_items.append(item)
        else:
            new_items.append(item)
            existing_stems[item_stem] = item_id

    if not payload.confirm:
        return {
            "status": "dry_run",
            "subjectId": norm_subject,
            "newCount": len(new_items),
            "updatedCount": len(updated_items),
            "duplicateCount": len(duplicates),
            "invalidCount": len(invalid_items),
            "duplicatesSample": duplicates[:5],
        }

    writes = [(master_ref.document(item["id"]), item) for item in (new_items + updated_items)]
    _commit_in_chunks(db, writes)

    pack_info = rebuild_and_upload_pack(norm_subject)
    return {
        "status": "success",
        "subjectId": norm_subject,
        "publishedCount": len(writes),
        "pack": pack_info,
    }


@app.patch("/v1/admin/content/{subject_id}/{item_id}")
def admin_edit_content(
    subject_id: str,
    item_id: str,
    payload: ContentEditPayload,
    admin: Dict[str, Any] = Depends(verify_admin),
):
    norm_subject = normalize_subject_id(subject_id)
    if not norm_subject:
        raise HTTPException(status_code=400, detail=f"Invalid subjectId: {subject_id}")
    db = get_db()
    doc_ref = (
        db.collection("master_content")
        .document(norm_subject)
        .collection("items")
        .document(item_id)
    )
    if not doc_ref.get().exists:
        raise HTTPException(status_code=404, detail="Content item not found")

    update_data = {
        k: v for k, v in payload.model_dump(exclude_unset=True).items() if v is not None
    }
    update_data["updatedAt"] = utc_iso()
    doc_ref.set(update_data, merge=True)

    pack_info = rebuild_and_upload_pack(norm_subject)
    return {"status": "success", "updatedId": item_id, "pack": pack_info}


@app.delete("/v1/admin/content/{subject_id}/{item_id}")
def admin_delete_content(
    subject_id: str,
    item_id: str,
    admin: Dict[str, Any] = Depends(verify_admin),
):
    norm_subject = normalize_subject_id(subject_id)
    if not norm_subject:
        raise HTTPException(status_code=400, detail=f"Invalid subjectId: {subject_id}")
    db = get_db()
    doc_ref = (
        db.collection("master_content")
        .document(norm_subject)
        .collection("items")
        .document(item_id)
    )
    if not doc_ref.get().exists:
        raise HTTPException(status_code=404, detail="Content item not found")
    doc_ref.delete()

    pack_info = rebuild_and_upload_pack(norm_subject)
    return {"status": "success", "deletedId": item_id, "pack": pack_info}


@app.post("/v1/admin/packs/rebuild")
def admin_rebuild_pack(
    subject_id: str = Query(..., description="Canonical subject ID or alias"),
    admin: Dict[str, Any] = Depends(verify_admin),
):
    norm_subject = normalize_subject_id(subject_id)
    if not norm_subject:
        raise HTTPException(status_code=400, detail=f"Invalid subject_id: {subject_id}")
    pack_info = rebuild_and_upload_pack(norm_subject)
    return {"status": "success", "pack": pack_info}


@app.post("/v1/admin/enrich")
def admin_enrich(
    subject_id: Optional[str] = None,
    admin: Dict[str, Any] = Depends(verify_admin),
):
    ai_client = get_genai_client()
    if ai_client is None:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="GEMINI_API_KEY is not configured on backend",
        )

    if subject_id:
        norm = normalize_subject_id(subject_id)
        if not norm:
            raise HTTPException(status_code=400, detail=f"Invalid subject_id: {subject_id}")
        subjects = [norm]
    else:
        subjects = sorted(CANONICAL_SUBJECTS)

    db = get_db()
    enriched_results = {}

    for s_id in subjects:
        master_ref = db.collection("master_content").document(s_id).collection("items")
        docs = list(master_ref.limit(50).stream())
        count = 0
        for doc in docs:
            data = doc.to_dict() or {}
            q_hi = str(data.get("questionHi") or "").strip()
            if not q_hi:
                continue
            exp_hi = str(data.get("explanationHi") or "").strip()
            if not exp_hi or len(exp_hi) < 20 or "व्याख्या देखें" in exp_hi:
                opts = data.get("optionsHi") or []
                correct_idx = int(data.get("correctIndex") or 0)
                correct_text = (
                    opts[correct_idx] if isinstance(opts, list) and 0 <= correct_idx < len(opts) else ""
                )
                prompt = (
                    f"RPSC/RSSB परीक्षा के इस प्रश्न की सटीक, तथ्यपरक हिंदी व्याख्या 2-3 वाक्यों में लिखें।\n"
                    f"प्रश्न: {q_hi}\nसही उत्तर: {correct_text}\n"
                    "अनावश्यक भूमिका या क्रॉस-रेफरेंस ('उपर्युक्त देखें') न लिखें।"
                )
                resp = ai_client.models.generate_content(
                    model="gemini-2.5-flash",
                    contents=prompt,
                )
                new_exp = (getattr(resp, "text", None) or "").strip()
                if len(new_exp) >= 15:
                    doc.reference.set(
                        {"explanationHi": new_exp[:4000], "updatedAt": utc_iso()},
                        merge=True,
                    )
                    count += 1

        pack_info = rebuild_and_upload_pack(s_id) if count > 0 else None
        enriched_results[s_id] = {"enrichedCount": count, "pack": pack_info}

    return {"status": "success", "results": enriched_results}


@app.post("/v1/admin/ai/current-affairs-ground")
def admin_generate_grounded_current_affairs(
    payload: GroundedGeneratePayload,
    admin: Dict[str, Any] = Depends(verify_admin),
):
    norm_subject = normalize_subject_id(payload.subjectId)
    if not norm_subject:
        raise HTTPException(
            status_code=400, detail=f"Invalid subjectId: {payload.subjectId}"
        )

    topic_hi = payload.topicHi.strip()
    if not topic_hi:
        raise HTTPException(status_code=400, detail="topicHi is required")

    ai_client = get_genai_client()
    if ai_client is None:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="GEMINI_API_KEY is not configured on backend",
        )

    db = get_db()
    master_ref = (
        db.collection("master_content").document(norm_subject).collection("items")
    )
    existing_docs = [doc.to_dict() or {} for doc in master_ref.limit(300).stream()]
    existing_stems = set()
    note_snippets: List[str] = []
    for item in existing_docs:
        q_text = item.get("questionHi") or item.get("question_hi") or ""
        if q_text:
            existing_stems.add(item.get("stemHash") or stem_sha256(q_text))
        title = item.get("titleHi") or item.get("title_hi") or ""
        content = item.get("contentHi") or item.get("content_hi") or ""
        if title and content and len(note_snippets) < 12:
            note_snippets.append(f"- {title}: {content[:280]}")

    target_count = max(1, min(payload.count, 10))
    context_block = (
        "\n".join(note_snippets)
        if note_snippets
        else "कोई अतिरिक्त स्थानीय नोट संदर्भ उपलब्ध नहीं।"
    )
    prompt = (
        f"आप RPSC RAS और RSSB परीक्षा विशेषज्ञ हैं। विषय '{norm_subject}' व प्रकरण '{topic_hi}' पर "
        f"{target_count} उच्च-स्तरीय बहुविकल्पीय प्रश्न (MCQ) हिंदी में बनाएं।\n"
        f"मौजूदा अध्ययन सामग्री संदर्भ:\n{context_block}\n\n"
        "केवल वैध JSON सरणी (JSON array) लौटाएं। प्रत्येक ऑब्जेक्ट में यह कुंजियाँ हों:\n"
        '[{"questionHi": "...", "optionsHi": ["...", "...", "...", "..."], '
        '"correctIndex": 0, "explanationHi": "...", "topicHi": "...", "difficulty": "मध्यम", '
        '"examSource": "RPSC/RSSB Web-Grounded"}]'
    )

    tools = None
    if payload.useWebSearch and hasattr(genai_types, "Tool"):
        tools = [genai_types.Tool(google_search=genai_types.GoogleSearch())]

    config = None
    if hasattr(genai_types, "GenerateContentConfig"):
        config_kwargs: Dict[str, Any] = {"response_mime_type": "application/json"}
        if tools:
            config_kwargs["tools"] = tools
        config = genai_types.GenerateContentConfig(**config_kwargs)

    resp = ai_client.models.generate_content(
        model="gemini-2.5-flash",
        contents=prompt,
        config=config,
    )

    raw_text = (getattr(resp, "text", None) or "").strip()
    if raw_text.startswith("```"):
        raw_text = re.sub(
            r"^```(?:json)?\s*|\s*```$", "", raw_text, flags=re.DOTALL
        ).strip()

    try:
        parsed = json.loads(raw_text) if raw_text else []
    except Exception as exc:
        raise HTTPException(
            status_code=502, detail=f"Invalid Gemini JSON response: {exc}"
        )

    if isinstance(parsed, dict):
        parsed = parsed.get("items") or parsed.get("questions") or []
    if not isinstance(parsed, list):
        parsed = []

    citations: List[Dict[str, str]] = []
    seen_urls = set()
    for cand in getattr(resp, "candidates", None) or []:
        g_meta = getattr(cand, "grounding_metadata", None)
        for chunk in getattr(g_meta, "grounding_chunks", None) or []:
            web = getattr(chunk, "web", None)
            uri = getattr(web, "uri", None) if web else None
            title = getattr(web, "title", None) if web else None
            if uri and uri not in seen_urls:
                seen_urls.add(uri)
                citations.append({"title": (title or uri)[:120], "url": uri})

    server_ts = utc_iso()
    accepted_items: List[Dict[str, Any]] = []
    queue_col = db.collection("ai_review_queue")

    for idx, row in enumerate(parsed):
        if not isinstance(row, dict):
            continue
        q_hi = str(row.get("questionHi") or "").strip()
        opts = [str(o).strip() for o in (row.get("optionsHi") or []) if str(o).strip()]
        ci = row.get("correctIndex")
        if not q_hi or len(opts) != 4 or not isinstance(ci, int) or not (0 <= ci <= 3):
            continue
        s_hash = stem_sha256(q_hi)
        if s_hash in existing_stems:
            continue
        existing_stems.add(s_hash)

        doc_id = f"wg_{int(time.time())}_{idx}_{s_hash[:8]}"
        exp_hi = str(row.get("explanationHi") or "").strip()
        if citations and exp_hi:
            source_titles = ", ".join(c["title"] for c in citations[:2])
            exp_hi = f"{exp_hi}\nस्रोत संदर्भ: {source_titles}"

        queue_doc = {
            "id": doc_id,
            "itemType": "AI_MCQ",
            "status": "PENDING",
            "subjectId": norm_subject,
            "topicHi": str(row.get("topicHi") or topic_hi)[:190],
            "uncertain": False,
            "questionHi": q_hi[:1900],
            "optionsHi": opts,
            "correctIndex": ci,
            "explanationHi": exp_hi[:9500],
            "examSource": str(row.get("examSource") or "Web-Grounded GK")[:190],
            "difficulty": str(row.get("difficulty") or "मध्यम")[:35],
            "stemHash": s_hash,
            "createdBy": admin.get("uid", ""),
            "createdAt": server_ts,
            "updatedAt": server_ts,
        }
        queue_col.document(doc_id).set(queue_doc)
        accepted_items.append(
            {
                "id": doc_id,
                "subjectId": norm_subject,
                "topicHi": queue_doc["topicHi"],
                "questionHi": queue_doc["questionHi"],
                "correctIndex": ci,
            }
        )

    return {
        "status": "success",
        "generatedCount": len(accepted_items),
        "items": accepted_items,
        "citations": citations,
    }


@app.get("/v1/admin/reports")
def get_admin_reports(
    status_filter: str = Query("OPEN", alias="status"),
    admin: Dict[str, Any] = Depends(verify_admin),
):
    db = get_db()
    reports_ref = (
        db.collection("question_reports")
        .where("status", "==", status_filter)
        .limit(100)
    )
    reports = [{"id": doc.id, **(doc.to_dict() or {})} for doc in reports_ref.stream()]
    return {"reports": reports}


@app.post("/v1/admin/reports/{report_id}/resolve")
def resolve_admin_report(
    report_id: str,
    resolved_data: Dict[str, Any],
    admin: Dict[str, Any] = Depends(verify_admin),
):
    db = get_db()
    report_ref = db.collection("question_reports").document(report_id)
    report_doc = report_ref.get()
    if not report_doc.exists:
        raise HTTPException(status_code=404, detail="Report not found")

    report_data = report_doc.to_dict() or {}
    mcq_id = report_data.get("mcqId")
    subject_id = normalize_subject_id(report_data.get("subjectId"))

    if mcq_id and subject_id:
        mcq_ref = (
            db.collection("master_content")
            .document(subject_id)
            .collection("items")
            .document(mcq_id)
        )
        updates = resolved_data.get("mcqUpdates") or {}
        if updates and mcq_ref.get().exists:
            mcq_ref.set({**updates, "updatedAt": utc_iso()}, merge=True)
            rebuild_and_upload_pack(subject_id)

    report_ref.set(
        {
            "status": "RESOLVED",
            "resolutionNote": str(resolved_data.get("resolutionNote") or "")[:500],
            "resolvedAt": utc_iso(),
            "resolvedBy": admin.get("uid", ""),
        },
        merge=True,
    )
    return {"status": "success", "resolvedId": report_id}


@app.post("/v1/quiz/submit")
def submit_quiz(
    payload: QuizSubmitPayload,
    user: Dict[str, Any] = Depends(verify_firebase_token),
):
    db = get_db()
    user_id = user["uid"]
    attempt_id = payload.attemptId
    norm_subject = normalize_subject_id(payload.subjectId) or "samanya_gyan"

    net_score = (
        payload.correctCount * payload.positiveMarks
        - payload.incorrectCount * payload.negativeMarks
    )
    writes: List[tuple[Any, Dict[str, Any]]] = []
    attempt_ref = (
        db.collection("users")
        .document(user_id)
        .collection("attempts")
        .document(attempt_id)
    )
    writes.append(
        (
            attempt_ref,
            {
                **payload.model_dump(),
                "subjectId": norm_subject,
                "netScore": round(net_score, 2),
                "syncedAt": utc_iso(),
            },
        )
    )

    for mistake in payload.mistakes:
        m_id = mistake.get("mcqId")
        if m_id:
            m_ref = (
                db.collection("users")
                .document(user_id)
                .collection("mistakes")
                .document(str(m_id))
            )
            writes.append(
                (m_ref, {**mistake, "userId": user_id, "updatedAt": utc_iso()})
            )

    _commit_in_chunks(db, writes)

    return {
        "status": "success",
        "attemptId": attempt_id,
        "netScore": round(net_score, 2),
        "percentile": None,
        "syncedAt": utc_iso(),
    }


def rebuild_and_upload_pack(subject_id: str) -> Dict[str, Any]:
    db = get_db()
    master_ref = (
        db.collection("master_content").document(subject_id).collection("items")
    )
    items = [doc.to_dict() or {} for doc in master_ref.stream()]

    version = int(time.time())
    now_iso = utc_iso()
    pack_data = {
        "subjectId": subject_id,
        "version": version,
        "items": items,
        "updatedAt": now_iso,
    }

    json_bytes = json.dumps(pack_data, ensure_ascii=False).encode("utf-8")
    compressed_bytes = gzip.compress(json_bytes)
    sha256_hash = hashlib.sha256(compressed_bytes).hexdigest()
    pack_filename = f"{subject_id}_v{version}.json.gz"

    r2_client = get_r2_client()
    r2_public_base = (os.getenv("R2_PUBLIC_BASE_URL") or "").strip().rstrip("/")
    if r2_client is not None:
        if not r2_public_base:
            raise HTTPException(
                status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
                detail="R2_PUBLIC_BASE_URL must be configured when R2 storage is active",
            )
        r2_bucket = os.getenv("R2_BUCKET_NAME", "vijeta-packs")
        r2_client.put_object(
            Bucket=r2_bucket,
            Key=f"packs/{pack_filename}",
            Body=compressed_bytes,
            ContentType="application/json",
            ContentEncoding="gzip",
            CacheControl="public, max-age=31536000, immutable",
        )
        pack_url = f"{r2_public_base}/packs/{pack_filename}"
    elif r2_public_base:
        pack_url = f"{r2_public_base}/packs/{pack_filename}"
    else:
        pack_url = ""

    manifest_ref = db.collection("system").document("manifest")
    manifest_doc = manifest_ref.get()
    manifest = (
        manifest_doc.to_dict()
        if manifest_doc.exists
        else {"manifestVersion": 1, "packs": {}}
    ) or {"manifestVersion": 1, "packs": {}}
    manifest.setdefault("packs", {})

    mcq_cnt = sum(1 for i in items if i.get("questionHi") or i.get("question_hi"))
    note_cnt = sum(1 for i in items if i.get("titleHi") or i.get("title_hi"))
    fc_cnt = sum(
        1 for i in items if i.get("frontHi") or i.get("front_hi") or i.get("front")
    )

    manifest["packs"][subject_id] = {
        "version": version,
        "mcqsCount": mcq_cnt,
        "notesCount": note_cnt,
        "flashcardsCount": fc_cnt,
        "url": pack_url,
        "sha256": sha256_hash,
        "sizeBytes": len(compressed_bytes),
    }
    manifest["updatedAt"] = now_iso
    manifest_ref.set(manifest)

    return manifest["packs"][subject_id]
