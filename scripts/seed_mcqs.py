#!/usr/bin/env python3
"""
Seed MCQs from a source JSON file into Firebase Firestore (`published_content` collection).
Normalizes, deduplicates by stemHash, classifies into Vijeta's 6 subjects & topics,
and writes idempotently in batches of 450.

Usage:
  python3 scripts/seed_mcqs.py --input "/path/to/mcq (1).json" --dry-run
  python3 scripts/seed_mcqs.py --input "/path/to/mcq (1).json" --credentials /path/to/serviceAccountKey.json
"""

import argparse
import base64
import hashlib
import json
import os
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from collections import Counter
from typing import Any, Dict, List, Optional, Tuple

DEFAULT_DATABASE_ID = "(default)"

# Keyword rules for classifying Rajasthan GK MCQs into Vijeta's 6 subjects & topics
SUBJECT_RULES: List[Tuple[str, str, List[str]]] = [
    ("bhugol", "संभाग एवं जिले", ["संभाग", "जिला", "जिले", "तहसील", "सीमा", "अक्षांश", "देशांतर"]),
    ("bhugol", "नदियाँ, झीलें एवं सिंचाई", ["नदी", "नदियाँ", "झील", "बांध", "सिंचाई", "नहर", "चम्बल", "लूनी", "बनास", "माही"]),
    ("bhugol", "भौतिक प्रदेश एवं जलवायु", ["अरावली", "थार", "मरुस्थल", "जलवायु", "वर्षा", "मानसून", "पठार", "पहाड़ी", "चोटी"]),
    ("bhugol", "खनिज, वन एवं वन्यजीव", ["खनिज", "अभयारण्य", "राष्ट्रीय उद्यान", "बाघ", "वन", "तांबा", "जिप्सम", "संगमरमर", "पेट्रोलियम"]),
    ("itihas", "सभ्यताएँ एवं प्राचीन इतिहास", ["सभ्यता", "कालीबंगा", "आहड़", "गणेश्वर", "बालाथल", "बैराठ", "हड़प्पा"]),
    ("itihas", "राजवंश एवं शासक", ["महाराणा", "राणा", "राजा", "राजवंश", "मेवाड़", "मारवाड़", "आमेर", "चौहान", "राठौड़", "कछवाहा", "सिसोदिया", "हल्दीघाटी", "प्रताप", "सांगा", "कुम्भा"]),
    ("itihas", "1857 की क्रांति एवं प्रजामंडल", ["1857", "क्रांति", "प्रजामंडल", "किसान आंदोलन", "बिजौलिया", "एकीकरण", "रियासत", "जामनालाल", "माणिक्यलाल"]),
    ("kala_sanskriti", "दुर्ग, महल एवं स्थापत्य", ["दुर्ग", "किला", "महल", "हवेली", "छतरी", "बावड़ी", "मंदिर", "कुम्भलगढ़", "चित्तौड़गढ़", "मेहरानगढ़", "आमेर दुर्ग"]),
    ("kala_sanskriti", "लोक देवता, संत एवं मेले", ["लोक देवता", "तेजाजी", "पाबूजी", "रामदेवजी", "गोगाजी", "मेला", "त्योहार", "संत", "मीरा", "दादू", "बिश्नोई"]),
    ("kala_sanskriti", "चित्रकला, नृत्य, संगीत एवं साहित्य", ["चित्रकला", "शैली", "नृत्य", "घूमर", "कालबेलिया", "गीत", "वाद्य", "साहित्य", "ग्रंथ", "राजस्थानी भाषा", "बोली", "वेशभूषा", "आभूषण"]),
    ("rajvyavastha", "राज्यपाल, मुख्यमंत्री एवं विधानसभा", ["राज्यपाल", "मुख्यमंत्री", "विधानसभा", "मंत्रिमण्डल", "मंत्रिपरिषद", "अनुच्छेद", "संविधान", "उच्च न्यायालय"]),
    ("rajvyavastha", "पंचायती राज एवं आयोग", ["पंचायती राज", "नगरपालिका", "आयोग", "लोक सेवा", "निर्वाचन", "मानवाधिकार", "सूचना आयोग", "लोकायुक्त"]),
    ("arthvyavastha", "उद्योग, ऊर्जा एवं योजनाएँ", ["उद्योग", "ऊर्जा", "सौर", "पवन", "योजना", "बजट", "जीडीपी", "कृषि", "पशुधन", "डेयरी", "जनगणना", "साक्षरता"]),
]


def normalize_stem(text: str) -> str:
    cleaned = re.sub(r"\s+", " ", text.strip().lower())
    cleaned = re.sub(r"[^\w\s\u0900-\u097F]", "", cleaned)
    return cleaned.strip()


def compute_stem_hash(text: str) -> str:
    return hashlib.sha256(normalize_stem(text).encode("utf-8")).hexdigest()


def classify_mcq(question_hi: str, explanation_hi: str) -> Tuple[str, str]:
    blob = f"{question_hi} {explanation_hi}"
    for subject_id, topic_hi, keywords in SUBJECT_RULES:
        if any(kw in blob for kw in keywords):
            return subject_id, topic_hi
    return "samanya_gyan", "विविध सामान्य ज्ञान"


def transform_mcqs(raw_items: List[dict], limit: Optional[int] = None) -> Tuple[List[dict], dict]:
    seen_hashes = set()
    docs: List[dict] = []
    stats = Counter()

    for item in raw_items:
        stats["total_raw"] += 1
        q_hi = (item.get("question_hi") or "").strip()
        opts_hi = [str(o).strip() for o in (item.get("options_hi") or []) if str(o).strip()]
        correct_idx = item.get("correctIndex")
        exp_hi = (item.get("explanation_hi") or "").strip()

        if not q_hi or len(opts_hi) < 2 or not isinstance(correct_idx, int) or not (0 <= correct_idx < len(opts_hi)):
            stats["skipped_invalid"] += 1
            continue

        stem_hash = compute_stem_hash(q_hi)
        if stem_hash in seen_hashes:
            stats["skipped_duplicate"] += 1
            continue
        seen_hashes.add(stem_hash)

        subject_id, topic_hi = classify_mcq(q_hi, exp_hi)
        stats[f"subject:{subject_id}"] += 1

        doc = {
            "_doc_id": f"mcq_{stem_hash[:16]}",
            "contentType": "MCQ",
            "subjectId": subject_id,
            "topicHi": topic_hi,
            "status": "APPROVED",
            "source": "curated_rajasthan_gk",
            "isAutoAddedFromExam": False,
            "isAiGenerated": False,
            "isCurrentAffairs": False,
            "questionHi": q_hi,
            "optionsHi": opts_hi,
            "correctIndex": correct_idx,
            "explanationHi": exp_hi or None,
            "stemHash": stem_hash,
            "createdBy": "seed_script",
        }
        docs.append(doc)
        stats["valid_unique"] += 1

        if limit and len(docs) >= limit:
            break

    return docs, dict(stats)


def transform_flashcards(raw_items: List[dict], limit: Optional[int] = None) -> Tuple[List[dict], dict]:
    seen_hashes = set()
    docs: List[dict] = []
    stats = Counter()

    for item in raw_items:
        stats["total_raw"] += 1
        front_hi = (item.get("front_hi") or "").strip()
        back_hi = (item.get("back_hi") or "").strip()
        subject_id = (item.get("subjectId") or "").strip() or "samanya_gyan"

        if not front_hi or not back_hi:
            stats["skipped_invalid"] += 1
            continue

        stem_hash = compute_stem_hash(front_hi)
        if stem_hash in seen_hashes:
            stats["skipped_duplicate"] += 1
            continue
        seen_hashes.add(stem_hash)

        _, topic_hi = classify_mcq(front_hi, back_hi)
        stats[f"subject:{subject_id}"] += 1

        docs.append({
            "_doc_id": f"fc_{stem_hash[:16]}",
            "contentType": "FLASHCARD",
            "subjectId": subject_id,
            "topicHi": topic_hi,
            "status": "APPROVED",
            "source": "curated_rajasthan_gk",
            "isAutoAddedFromExam": False,
            "isAiGenerated": False,
            "isCurrentAffairs": False,
            "frontHi": front_hi,
            "backHi": back_hi,
            "stemHash": stem_hash,
            "createdBy": "seed_script",
        })
        stats["valid_unique"] += 1
        if limit and len(docs) >= limit:
            break

    return docs, dict(stats)


def transform_notes(raw_items: List[dict], limit: Optional[int] = None) -> Tuple[List[dict], dict]:
    seen_hashes = set()
    docs: List[dict] = []
    stats = Counter()

    for item in raw_items:
        stats["total_raw"] += 1
        title_hi = (item.get("title_hi") or "").strip()
        content_hi = (item.get("content_hi") or "").strip()
        subject_id = (item.get("subjectId") or "").strip() or "samanya_gyan"
        is_ca = bool(item.get("isCurrentAffairs", False))

        if not title_hi or not content_hi:
            stats["skipped_invalid"] += 1
            continue

        stem_hash = compute_stem_hash(title_hi)
        if stem_hash in seen_hashes:
            stats["skipped_duplicate"] += 1
            continue
        seen_hashes.add(stem_hash)

        _, topic_hi = classify_mcq(title_hi, content_hi)
        stats[f"subject:{subject_id}"] += 1

        docs.append({
            "_doc_id": f"note_{stem_hash[:16]}",
            "contentType": "NOTE",
            "subjectId": subject_id,
            "topicHi": topic_hi,
            "status": "APPROVED",
            "source": "curated_rajasthan_gk",
            "isAutoAddedFromExam": False,
            "isAiGenerated": False,
            "isCurrentAffairs": is_ca,
            "titleHi": title_hi,
            "contentHi": content_hi,
            "stemHash": stem_hash,
            "createdBy": "seed_script",
        })
        stats["valid_unique"] += 1
        if limit and len(docs) >= limit:
            break

    return docs, dict(stats)


def _b64url(data: bytes) -> str:
    return base64.urlsafe_b64encode(data).rstrip(b"=").decode("ascii")


def _get_access_token(sa: dict) -> str:
    from cryptography.hazmat.primitives import hashes, serialization
    from cryptography.hazmat.primitives.asymmetric import padding

    now = int(time.time())
    header = _b64url(json.dumps({"alg": "RS256", "typ": "JWT"}).encode("utf-8"))
    claim = _b64url(json.dumps({
        "iss": sa["client_email"],
        "scope": "https://www.googleapis.com/auth/datastore",
        "aud": "https://oauth2.googleapis.com/token",
        "iat": now,
        "exp": now + 3600,
    }).encode("utf-8"))
    signing_input = f"{header}.{claim}".encode("ascii")

    private_key = serialization.load_pem_private_key(sa["private_key"].encode("utf-8"), password=None)
    signature = private_key.sign(signing_input, padding.PKCS1v15(), hashes.SHA256())
    jwt_token = f"{header}.{claim}.{_b64url(signature)}"

    body = urllib.parse.urlencode({
        "grant_type": "urn:ietf:params:oauth:grant-type:jwt-bearer",
        "assertion": jwt_token,
    }).encode("utf-8")
    req = urllib.request.Request("https://oauth2.googleapis.com/token", data=body, method="POST")
    with urllib.request.urlopen(req, timeout=30) as resp:
        return json.loads(resp.read().decode("utf-8"))["access_token"]


def _to_firestore_value(val: Any) -> dict:
    if val is None:
        return {"nullValue": None}
    if isinstance(val, bool):
        return {"booleanValue": val}
    if isinstance(val, int):
        return {"integerValue": str(val)}
    if isinstance(val, float):
        return {"doubleValue": val}
    if isinstance(val, str):
        return {"stringValue": val}
    if isinstance(val, list):
        return {"arrayValue": {"values": [_to_firestore_value(v) for v in val]}}
    if isinstance(val, dict):
        return {"mapValue": {"fields": {k: _to_firestore_value(v) for k, v in val.items()}}}
    return {"stringValue": str(val)}


def upload_to_firestore(docs: List[dict], credentials_path: Optional[str], database_id: str) -> None:
    if not credentials_path:
        print("ERROR: --credentials path is required.", file=sys.stderr)
        sys.exit(1)

    with open(credentials_path, "r", encoding="utf-8") as f:
        sa = json.load(f)

    project_id = sa["project_id"]
    token = _get_access_token(sa)
    url = f"https://firestore.googleapis.com/v1/projects/{project_id}/databases/{database_id}/documents:batchWrite"
    doc_prefix = f"projects/{project_id}/databases/{database_id}/documents/published_content"

    batch_size = 450
    total = len(docs)
    now_iso = time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime())

    for start in range(0, total, batch_size):
        chunk = docs[start : start + batch_size]
        writes = []
        for doc in chunk:
            doc_id = doc.pop("_doc_id")
            fields = {k: _to_firestore_value(v) for k, v in doc.items() if v is not None}
            fields["createdAt"] = {"timestampValue": now_iso}
            fields["updatedAt"] = {"timestampValue": now_iso}
            writes.append({
                "update": {
                    "name": f"{doc_prefix}/{doc_id}",
                    "fields": fields,
                }
            })

        payload = json.dumps({"writes": writes}).encode("utf-8")
        req = urllib.request.Request(
            url,
            data=payload,
            headers={
                "Authorization": f"Bearer {token}",
                "Content-Type": "application/json",
            },
            method="POST",
        )
        try:
            with urllib.request.urlopen(req, timeout=60) as resp:
                resp.read()
        except urllib.error.HTTPError as e:
            err_body = e.read().decode("utf-8", errors="replace")
            print(f"HTTP {e.code} error on batch {start}: {err_body}", file=sys.stderr)
            sys.exit(1)
        print(f"Uploaded {min(start + batch_size, total)} / {total}...")


def main() -> None:
    parser = argparse.ArgumentParser(description="Seed MCQs into Vijeta Firestore.")
    parser.add_argument("--input", required=True, help="Path to source JSON file")
    parser.add_argument("--type", choices=["mcq", "flashcard", "note"], default="mcq", help="Content type to seed")
    parser.add_argument("--credentials", default=os.environ.get("GOOGLE_APPLICATION_CREDENTIALS"), help="Path to Firebase service account JSON")
    parser.add_argument("--database-id", default=DEFAULT_DATABASE_ID, help="Firestore database ID")
    parser.add_argument("--limit", type=int, default=None, help="Max number of MCQs to seed")
    parser.add_argument("--dry-run", action="store_true", help="Parse and print stats without uploading")
    args = parser.parse_args()

    with open(args.input, "r", encoding="utf-8") as f:
        raw_items = json.load(f)

    if args.type == "mcq":
        docs, stats = transform_mcqs(raw_items, limit=args.limit)
    elif args.type == "flashcard":
        docs, stats = transform_flashcards(raw_items, limit=args.limit)
    else:
        docs, stats = transform_notes(raw_items, limit=args.limit)
    print("Transformation summary:")
    for k, v in sorted(stats.items()):
        print(f"  {k}: {v}")

    if args.dry_run:
        if docs:
            print("\nSample Firestore document:")
            print(json.dumps(docs[0], ensure_ascii=False, indent=2))
        return

    if not args.credentials and not os.environ.get("GOOGLE_APPLICATION_CREDENTIALS"):
        print("ERROR: Provide --credentials /path/to/serviceAccountKey.json or set GOOGLE_APPLICATION_CREDENTIALS", file=sys.stderr)
        sys.exit(1)

    upload_to_firestore(docs, args.credentials, args.database_id)
    print("Done!")


if __name__ == "__main__":
    main()
