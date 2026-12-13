import os
import json
import gzip
import hashlib
import time
from datetime import datetime
from typing import List, Optional, Dict, Any
from fastapi import FastAPI, Header, HTTPException, Depends, status
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel, Field
import firebase_admin
from firebase_admin import credentials, auth as fb_auth, firestore
import google.generativeai as genai
import boto3
from botocore.config import Config

# Initialize Firebase Admin
if not firebase_admin._apps:
    cred_path = os.getenv("GOOGLE_APPLICATION_CREDENTIALS")
    if cred_path and os.path.exists(cred_path):
        cred = credentials.Certificate(cred_path)
        firebase_admin.initialize_app(cred)
    else:
        firebase_admin.initialize_app()

db = firestore.client()

# Initialize Gemini AI
gemini_api_key = os.getenv("GEMINI_API_KEY")
if gemini_api_key:
    genai.configure(api_key=gemini_api_key)

# Initialize R2 / S3 client
r2_client = None
R2_BUCKET = os.getenv("R2_BUCKET_NAME", "vijeta-packs")
R2_ENDPOINT = os.getenv("R2_ENDPOINT_URL") # e.g. https://<account_id>.r2.cloudflarestorage.com
R2_ACCESS_KEY = os.getenv("R2_ACCESS_KEY_ID")
R2_SECRET_KEY = os.getenv("R2_SECRET_ACCESS_KEY")

if R2_ENDPOINT and R2_ACCESS_KEY and R2_SECRET_KEY:
    r2_client = boto3.client(
        's3',
        endpoint_url=R2_ENDPOINT,
        aws_access_key_id=R2_ACCESS_KEY,
        aws_secret_access_key=R2_SECRET_KEY,
        config=Config(signature_version='s3v4')
    )

# Public base URL for pack CDN links (defaults to legacy cdn.vijeta.app if unset)
R2_PUBLIC_BASE_URL = os.getenv("R2_PUBLIC_BASE_URL", "https://cdn.vijeta.app")

app = FastAPI(title="VIJETA Cloud Run API", version="1.0.0")

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

# Auth Dependency
async def verify_firebase_token(authorization: Optional[str] = Header(None)) -> Dict[str, Any]:
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Missing or invalid Authorization Bearer token"
        )
    token = authorization.split(" ")[1]
    try:
        decoded_token = fb_auth.verify_id_token(token)
        return decoded_token
    except Exception as e:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail=f"Invalid Firebase token: {str(e)}"
        )

async def verify_admin(user: Dict[str, Any] = Depends(verify_firebase_token)) -> Dict[str, Any]:
    # Enforce Firebase Custom Claim admin == true.
    # Bootstrap admin email is only honored when BOOTSTRAP_ADMIN_EMAIL is explicitly set
    # (e.g., during initial deployment before custom claims are provisioned).
    is_admin = user.get("admin") is True
    bootstrap_email = os.getenv("BOOTSTRAP_ADMIN_EMAIL")
    email = user.get("email", "")
    if not is_admin:
        if bootstrap_email and email == bootstrap_email:
            pass  # one-time bootstrap path
        else:
            raise HTTPException(
                status_code=status.HTTP_403_FORBIDDEN,
                detail="Admin privileges required (custom claim admin=true)"
            )
    return user

# Models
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

@app.get("/v1/manifest")
def get_manifest():
    doc_ref = db.collection("system").document("manifest")
    doc = doc_ref.get()
    if doc.exists:
        return doc.to_dict()
    # Default initial manifest
    return {
        "manifestVersion": 1,
        "updatedAt": datetime.utcnow().isoformat() + "Z",
        "packs": {
            "itihas": { "version": 1, "mcqsCount": 100, "notesCount": 20, "flashcardsCount": 30, "url": "", "sha256": "", "sizeBytes": 1024 }
        }
    }

@app.post("/v1/admin/import")
def admin_import(payload: ImportPayload, admin: Dict[str, Any] = Depends(verify_admin)):
    subject_id = payload.subjectId
    items = payload.items
    confirm = payload.confirm

    # Dry-run analysis & fuzzy duplicate check against Firestore master
    master_ref = db.collection("master_content").document(subject_id).collection("items")
    existing_docs = {doc.id: doc.to_dict() for doc in master_ref.stream()}

    new_items = []
    updated_items = []
    duplicates = []
    invalid_items = []

    for item in items:
        item_id = item.get("id") or hashlib.sha256(item.get("questionHi", "").encode()).hexdigest()[:16]
        item["id"] = item_id
        if not item.get("questionHi") and not item.get("front"):
            invalid_items.append(item)
            continue
        
        # Check duplicate
        is_dup = False
        for ex_id, ex_data in existing_docs.items():
            if ex_data.get("questionHi") == item.get("questionHi") and item.get("questionHi"):
                is_dup = True
                duplicates.append({"incoming": item, "existingId": ex_id})
                break
        
        if not is_dup:
            if item_id in existing_docs:
                updated_items.append(item)
            else:
                new_items.append(item)

    if not confirm:
        return {
            "status": "dry_run",
            "subjectId": subject_id,
            "newCount": len(new_items),
            "updatedCount": len(updated_items),
            "duplicateCount": len(duplicates),
            "invalidCount": len(invalid_items),
            "duplicatesSample": duplicates[:5]
        }

    # Commit import to Firestore master in chunks of <= 450 ops per batch
    all_items = new_items + updated_items
    for chunk_start in range(0, len(all_items), 450):
        chunk = all_items[chunk_start:chunk_start + 450]
        batch = db.batch()
        for item in chunk:
            doc_ref = master_ref.document(item["id"])
            batch.set(doc_ref, item, merge=True)
        batch.commit()

    # Rebuild pack and update manifest
    pack_info = rebuild_and_upload_pack(subject_id)

    return {
        "status": "success",
        "publishedCount": len(new_items) + len(updated_items),
        "pack": pack_info
    }

@app.patch("/v1/admin/content/{subject_id}/{item_id}")
def admin_edit_content(subject_id: str, item_id: str, payload: ContentEditPayload, admin: Dict[str, Any] = Depends(verify_admin)):
    doc_ref = db.collection("master_content").document(subject_id).collection("items").document(item_id)
    doc = doc_ref.get()
    if not doc.exists:
        raise HTTPException(status_code=404, detail="Content item not found")
    
    update_data = {k: v for k, v in payload.dict(exclude_unset=True).items() if v is not None}
    update_data["updatedAt"] = datetime.utcnow().isoformat() + "Z"
    doc_ref.set(update_data, merge=True)

    pack_info = rebuild_and_upload_pack(subject_id)
    return {"status": "success", "updatedId": item_id, "pack": pack_info}

@app.delete("/v1/admin/content/{subject_id}/{item_id}")
def admin_delete_content(subject_id: str, item_id: str, admin: Dict[str, Any] = Depends(verify_admin)):
    doc_ref = db.collection("master_content").document(subject_id).collection("items").document(item_id)
    if not doc_ref.get().exists:
        raise HTTPException(status_code=404, detail="Content item not found")
    doc_ref.delete()

    pack_info = rebuild_and_upload_pack(subject_id)
    return {"status": "success", "deletedId": item_id, "pack": pack_info}

@app.post("/v1/admin/enrich")
def admin_enrich(subject_id: Optional[str] = None, admin: Dict[str, Any] = Depends(verify_admin)):
    subjects = [subject_id] if subject_id else ["itihas", "bhugol", "kala_sanskriti", "rajvyavastha", "arthvyavastha", "samanya_gyan"]
    enriched_results = {}

    model = None
    if gemini_api_key:
        try:
            model = genai.GenerativeModel("gemini-2.5-flash")
        except Exception:
            model = None

    for s_id in subjects:
        master_ref = db.collection("master_content").document(s_id).collection("items")
        docs = list(master_ref.limit(50).stream())
        count = 0
        for doc in docs:
            data = doc.to_dict()
            exp_hi = data.get("explanationHi", "")
            exp_en = data.get("explanationEn", "")
            q_hi = data.get("questionHi", "")
            q_en = data.get("questionEn", "")
            opts_hi = data.get("optionsHi", [])
            opts_en = data.get("optionsEn", [])
            correct_idx = data.get("correctIndex", 0)
            correct_text = opts_hi[correct_idx] if opts_hi and isinstance(correct_idx, int) and 0 <= correct_idx < len(opts_hi) else ""

            needs_enrich = (
                not exp_hi or "व्याख्या" in exp_hi or len(exp_hi) < 15 or
                not q_en or not opts_en or any(not o for o in opts_en) or not exp_en
            )
            if not needs_enrich:
                continue

            prompt = (
                "You are an expert Rajasthan GK (RPSC/RSSB) question author. "
                "Given the following Hindi MCQ, generate: (1) a detailed Hindi explanation (explanationHi), "
                "(2) an English translation of the question (questionEn), (3) English translations of all 4 options (optionsEn), "
                "(4) an English explanation (explanationEn). "
                f"Question (Hindi): {q_hi}\n"
                f"Options (Hindi): {opts_hi}\n"
                f"Correct option index: {correct_idx} ('{correct_text}')\n"
                "Respond strictly as JSON with keys: explanationHi, questionEn, optionsEn (list of 4 strings), explanationEn."
            )

            new_exp_hi = exp_hi
            new_q_en = q_en
            new_opts_en = opts_en
            new_exp_en = exp_en

            if model:
                try:
                    resp = model.generate_content(prompt)
                    text = resp.text or "{}"
                    import json as _json
                    start = text.find("{")
                    end = text.rfind("}") + 1
                    if start != -1 and end > start:
                        parsed = _json.loads(text[start:end])
                        new_exp_hi = parsed.get("explanationHi", exp_hi)
                        new_q_en = parsed.get("questionEn", q_en)
                        new_opts_en = parsed.get("optionsEn", opts_en) if isinstance(parsed.get("optionsEn"), list) else opts_en
                        new_exp_en = parsed.get("explanationEn", exp_en)
                except Exception as e:
                    print(f"Gemini enrich failed for {doc.id}: {e}")

            update_data = {}
            if needs_enrich and (not exp_hi or "व्याख्या" in exp_hi or len(exp_hi) < 15):
                update_data["explanationHi"] = new_exp_hi
            if not q_en:
                update_data["questionEn"] = new_q_en
            if not opts_en or any(not o for o in opts_en):
                update_data["optionsEn"] = new_opts_en
            if not exp_en:
                update_data["explanationEn"] = new_exp_en

            if update_data:
                update_data["updatedAt"] = datetime.utcnow().isoformat() + "Z"
                doc.reference.set(update_data, merge=True)
                count += 1

        pack_info = rebuild_and_upload_pack(s_id)
        enriched_results[s_id] = {"enrichedCount": count, "pack": pack_info}

    return {"status": "success", "results": enriched_results}

@app.get("/v1/admin/reports")
def get_admin_reports(admin: Dict[str, Any] = Depends(verify_admin)):
    reports_ref = db.collection("question_reports").where("status", "==", "PENDING").limit(100)
    reports = [ {"id": doc.id, **doc.to_dict()} for doc in reports_ref.stream() ]
    return {"reports": reports}

@app.post("/v1/admin/reports/{report_id}/resolve")
def resolve_admin_report(report_id: str, resolved_data: Dict[str, Any], admin: Dict[str, Any] = Depends(verify_admin)):
    report_ref = db.collection("question_reports").document(report_id)
    report_doc = report_ref.get()
    if not report_doc.exists:
        raise HTTPException(status_code=404, detail="Report not found")
    
    report_data = report_doc.to_dict()
    mcq_id = report_data.get("mcqId")
    subject_id = report_data.get("subjectId")

    if mcq_id and subject_id:
        mcq_ref = db.collection("master_content").document(subject_id).collection("items").document(mcq_id)
        if mcq_ref.get().exists:
            mcq_ref.set(resolved_data.get("mcqUpdates", {}), merge=True)
            rebuild_and_upload_pack(subject_id)

    report_ref.set({"status": "RESOLVED", "resolvedAt": datetime.utcnow().isoformat() + "Z"}, merge=True)
    return {"status": "success", "resolvedId": report_id}

@app.post("/v1/quiz/submit")
def submit_quiz(payload: QuizSubmitPayload, user: Dict[str, Any] = Depends(verify_firebase_token)):
    user_id = user["uid"]
    attempt_id = payload.attemptId

    # Save attempt and mistakes atomically in Firestore
    batch = db.batch()
    attempt_ref = db.collection("users").document(user_id).collection("attempts").document(attempt_id)
    batch.set(attempt_ref, payload.dict(), merge=True)

    for mistake in payload.mistakes:
        m_id = mistake.get("mcqId")
        if m_id:
            m_ref = db.collection("users").document(user_id).collection("mistakes").document(m_id)
            batch.set(m_ref, {**mistake, "userId": user_id, "updatedAt": datetime.utcnow().isoformat() + "Z"}, merge=True)

    batch.commit()

    # Calculate real percentile from stored attempt stats for this subject/topic
    attempts_ref = db.collection("users").document(user_id).collection("attempts")
    all_attempts = [
        doc.to_dict() for doc in attempts_ref.where("subjectId", "==", payload.subjectId).stream()
    ]
    scored = [
        a for a in all_attempts
        if a.get("status") == "COMPLETED" and isinstance(a.get("score"), (int, float))
    ]
    current_score = float(payload.correctCount) * 2.0 - float(payload.incorrectCount) * (2.0 / 3.0)
    current_score = max(current_score, 0.0)
    if scored:
        below_or_equal = sum(1 for s in scored if float(s["score"]) <= current_score)
        percentile = round((below_or_equal / len(scored)) * 100.0, 2)
    else:
        percentile = 0.0

    return {
        "status": "success",
        "attemptId": attempt_id,
        "percentile": percentile,
        "syncedAt": datetime.utcnow().isoformat() + "Z"
    }

def rebuild_and_upload_pack(subject_id: str) -> Dict[str, Any]:
    master_ref = db.collection("master_content").document(subject_id).collection("items")
    items = [doc.to_dict() for doc in master_ref.stream()]
    
    pack_data = {
        "subjectId": subject_id,
        "version": int(time.time()),
        "items": items,
        "updatedAt": datetime.utcnow().isoformat() + "Z"
    }

    json_bytes = json.dumps(pack_data, ensure_ascii=False).encode('utf-8')
    compressed_bytes = gzip.compress(json_bytes)
    sha256_hash = hashlib.sha256(compressed_bytes).hexdigest()

    pack_filename = f"{subject_id}_v{pack_data['version']}.json.gz"

    # Upload to Cloudflare R2 if configured
    pack_url = f"{R2_PUBLIC_BASE_URL}/packs/{pack_filename}"
    if r2_client:
        try:
            r2_client.put_object(
                Bucket=R2_BUCKET,
                Key=f"packs/{pack_filename}",
                Body=compressed_bytes,
                ContentType="application/json",
                ContentEncoding="gzip",
                CacheControl="public, max-age=31536000, immutable"
            )
        except Exception as e:
            print(f"R2 upload error: {e}")

    # Update manifest in Firestore
    manifest_ref = db.collection("system").document("manifest")
    manifest_doc = manifest_ref.get()
    manifest = manifest_doc.to_dict() if manifest_doc.exists else {"manifestVersion": 1, "packs": {}}
    
    mcq_cnt = sum(1 for i in items if "questionHi" in i)
    note_cnt = sum(1 for i in items if "titleHi" in i)
    fc_cnt = sum(1 for i in items if "front" in i)

    manifest["packs"][subject_id] = {
        "version": pack_data["version"],
        "mcqsCount": mcq_cnt,
        "notesCount": note_cnt,
        "flashcardsCount": fc_cnt,
        "url": pack_url,
        "sha256": sha256_hash,
        "sizeBytes": len(compressed_bytes)
    }
    manifest["updatedAt"] = datetime.utcnow().isoformat() + "Z"
    manifest_ref.set(manifest)

    # Upload manifest.json to Cloudflare R2 as packs/manifest.json
    if r2_client:
        try:
            manifest_bytes = json.dumps(manifest, ensure_ascii=False).encode("utf-8")
            r2_client.put_object(
                Bucket=R2_BUCKET,
                Key="packs/manifest.json",
                Body=manifest_bytes,
                ContentType="application/json",
                CacheControl="public, max-age=60, must-revalidate"
            )
        except Exception as e:
            print(f"R2 manifest upload error: {e}")

    return manifest["packs"][subject_id]
