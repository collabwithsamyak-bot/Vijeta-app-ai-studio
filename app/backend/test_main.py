"""Pytest suite for app/backend/main.py with mocked Firestore, R2, Auth, and Gemini."""

import sys
import types
import json
import gzip
import hashlib
from datetime import datetime
from unittest.mock import MagicMock, patch

# ---------------------------------------------------------------------------
# Stub out heavy optional deps before importing main
# ---------------------------------------------------------------------------

firebase_admin_stub = types.ModuleType("firebase_admin")
firebase_admin_stub._apps = {}
class _DummyCred:
    @classmethod
    def Certificate(cls, path):
        return path
firebase_admin_stub.credentials = _DummyCred
firebase_admin_stub.initialize_app = lambda *a, **k: None
sys.modules["firebase_admin"] = firebase_admin_stub

fb_auth_stub = types.ModuleType("firebase_admin.auth")
fb_auth_stub.verify_id_token = lambda token: {"uid": "test_uid", "email": "admin@example.com", "admin": True}
sys.modules["firebase_admin.auth"] = fb_auth_stub

firestore_stub = types.ModuleType("firebase_admin.firestore")
firestore_stub.SERVER_TIMESTAMP = "__SERVER_TIMESTAMP__"
sys.modules["firebase_admin.firestore"] = firestore_stub

genai_stub = types.ModuleType("google.generativeai")
genai_stub.configure = lambda *a, **k: None
genai_stub.GenerativeModel = lambda *a, **k: MagicMock()
sys.modules["google.generativeai"] = genai_stub

boto3_stub = types.ModuleType("boto3")
boto3_stub.client = lambda *a, **k: MagicMock()
sys.modules["boto3"] = boto3_stub

botocore_stub = types.ModuleType("botocore.config")
botocore_stub.Config = lambda **k: {}
sys.modules["botocore.config"] = botocore_stub

# ---------------------------------------------------------------------------
from fastapi.testclient import TestClient
import main


# ---------------------------------------------------------------------------
# Fake Firestore document / collection / batch
# ---------------------------------------------------------------------------

class FakeDoc:
    def __init__(self, data=None, exists=True, doc_id="doc1"):
        self._data = data or {}
        self.exists = exists
        self.id = doc_id
        self.updates = []

    def to_dict(self):
        return dict(self._data)

    def get(self):
        return self

    def set(self, data, merge=False):
        if merge:
            self._data.update(data)
        else:
            self._data = dict(data)
        self.updates.append(data)
        return self

    def delete(self):
        self._data = {}
        self.exists = False
        return self

    @property
    def reference(self):
        return self


class FakeCollection:
    def __init__(self, docs=None):
        self._docs = {d.id: d for d in (docs or [])}

    def document(self, doc_id="doc1"):
        return self._docs.get(doc_id, FakeDoc(doc_id=doc_id))

    def stream(self):
        return list(self._docs.values())

    def limit(self, n):
        return self

    def where(self, field, op, value):
        return self


class FakeBatch:
    def __init__(self):
        self.ops = []
        self.committed = False

    def set(self, doc_ref, data, merge=False):
        self.ops.append((doc_ref, data, merge))
        return self

    def commit(self):
        self.committed = True


class FakeDb:
    def __init__(self, docs_by_path=None):
        self._docs_by_path = docs_by_path or {}
        self.batch_calls = []
        self.doc_calls = []

    def batch(self):
        b = FakeBatch()
        self.batch_calls.append(b)
        return b

    def collection(self, path):
        col = FakeCollection(self._docs_by_path.get(path, []))
        col._db = self
        col._path = path
        return col

    def document(self, path):
        self.doc_calls.append(path)
        return FakeDoc(doc_id=path.split("/")[-1])


# ---------------------------------------------------------------------------
# Fixtures
# ---------------------------------------------------------------------------

def make_client(monkeypatch, docs_by_path=None, admin_claims=None):
    fake_db = FakeDb(docs_by_path or {})
    monkeypatch.setattr(main, "db", fake_db)
    monkeypatch.setattr(main, "r2_client", None)

    # Patch token verification to return controlled claims
    def fake_verify(token):
        return {"uid": "test_uid", "email": "admin@example.com", "admin": bool(admin_claims)}
    monkeypatch.setattr(main.fb_auth, "verify_id_token", fake_verify)

    return TestClient(main.app), fake_db


# ---------------------------------------------------------------------------
# Tests
# ---------------------------------------------------------------------------

def test_verify_admin_enforces_custom_claim(monkeypatch):
    """admin==true required unless BOOTSTRAP_ADMIN_EMAIL matches."""
    client, _ = make_client(monkeypatch, admin_claims=True)
    resp = client.post(
        "/v1/admin/enrich",
        headers={"Authorization": "Bearer fake"},
        json={"subjectId": "itihas"},
    )
    assert resp.status_code == 200, resp.text


def test_verify_admin_rejects_non_admin(monkeypatch):
    client, _ = make_client(monkeypatch, admin_claims=False)
    resp = client.post(
        "/v1/admin/enrich",
        headers={"Authorization": "Bearer fake"},
        json={"subjectId": "itihas"},
    )
    assert resp.status_code == 403, resp.text


def test_verify_admin_bootstrap_email_gated(monkeypatch):
    """Without BOOTSTRAP_ADMIN_EMAIL, email bypass must not work."""
    monkeypatch.setenv("BOOTSTRAP_ADMIN_EMAIL", "")
    client, _ = make_client(monkeypatch, admin_claims=False)
    resp = client.post(
        "/v1/admin/enrich",
        headers={"Authorization": "Bearer fake"},
        json={"subjectId": "itihas"},
    )
    assert resp.status_code == 403, resp.text


def test_admin_import_chunks_batch_under_450(monkeypatch):
    """admin_import must split writes into batches of <= 450 ops."""
    subject = "itihas"
    items = [{"questionHi": f"Q{i}", "optionsHi": ["a","b","c","d"], "correctIndex": 0} for i in range(1000)]
    docs = [FakeDoc(doc_id=f"existing_{i}", data={"questionHi": f"existing_{i}"}) for i in range(5)]
    fake_db = FakeDb({f"master_content/{subject}/items": docs})
    monkeypatch.setattr(main, "db", fake_db)
    monkeypatch.setattr(main, "r2_client", None)

    def fake_verify(token):
        return {"uid": "u", "email": "a@b.com", "admin": True}
    monkeypatch.setattr(main.fb_auth, "verify_id_token", fake_verify)

    client = TestClient(main.app)
    resp = client.post(
        "/v1/admin/import",
        headers={"Authorization": "Bearer fake"},
        json={"subjectId": subject, "items": items, "confirm": True},
    )
    assert resp.status_code == 200, resp.text
    body = resp.json()
    assert body["status"] == "success"

    # Verify batches were chunked: no single batch > 450 ops
    for b in fake_db.batch_calls:
        assert len(b.ops) <= 450, f"Batch had {len(b.ops)} ops (>450)"


def test_submit_quiz_real_percentile(monkeypatch):
    """submit_quiz must compute percentile from stored attempts, not hardcoded 88.5."""
    subject = "itihas"
    # 4 prior attempts with scores: 10, 20, 30, 40
    prior = []
    for i, score in enumerate([10.0, 20.0, 30.0, 40.0]):
        d = FakeDoc(data={
            "subjectId": subject,
            "status": "COMPLETED",
            "score": score,
            "correctCount": 5,
            "incorrectCount": 0,
        })
        prior.append(d)
    fake_db = FakeDb({f"users/test_uid/attempts": prior})
    monkeypatch.setattr(main, "db", fake_db)

    def fake_verify(token):
        return {"uid": "test_uid", "email": "a@b.com", "admin": False}
    monkeypatch.setattr(main.fb_auth, "verify_id_token", fake_verify)

    client = TestClient(main.app)
    # New attempt score = 35.0 (below 40, above 30) -> 3 of 4 <= 35 -> 75th percentile
    resp = client.post(
        "/v1/quiz/submit",
        headers={"Authorization": "Bearer fake"},
        json={
            "attemptId": "att_new",
            "subjectId": subject,
            "topicHi": "इतिहास",
            "correctCount": 18,
            "incorrectCount": 0,
            "skippedCount": 0,
            "timeConsumedSeconds": 600,
            "answers": {},
            "mistakes": [],
        },
    )
    assert resp.status_code == 200, resp.text
    body = resp.json()
    assert body["percentile"] == 75.0, f"Expected 75.0, got {body['percentile']}"
    assert body["percentile"] != 88.5


def test_rebuild_upload_pack_uses_r2_public_base_url(monkeypatch):
    """pack_url must use R2_PUBLIC_BASE_URL env var, not hardcoded cdn.vijeta.app."""
    monkeypatch.setenv("R2_PUBLIC_BASE_URL", "https://my-bucket.r2.cloudflarestorage.com")
    # Reload main to pick up env
    import importlib
    importlib.reload(main)

    subject = "itihas"
    docs = [FakeDoc(data={"questionHi": "Q1", "titleHi": "T1"})]
    fake_db = FakeDb({f"master_content/{subject}/items": docs})
    monkeypatch.setattr(main, "db", fake_db)
    monkeypatch.setattr(main, "r2_client", None)

    def fake_verify(token):
        return {"uid": "u", "email": "a@b.com", "admin": True}
    monkeypatch.setattr(main.fb_auth, "verify_id_token", fake_verify)

    client = TestClient(main.app)
    resp = client.post(
        "/v1/admin/import",
        headers={"Authorization": "Bearer fake"},
        json={"subjectId": subject, "items": [], "confirm": True},
    )
    assert resp.status_code == 200, resp.text
    body = resp.json()
    assert "my-bucket.r2.cloudflarestorage.com" in body["pack"]["url"], body


def test_rebuild_upload_pack_uploads_manifest_to_r2(monkeypatch):
    """manifest.json must be uploaded to R2 packs/manifest.json."""
    fake_r2 = MagicMock()
    monkeypatch.setattr(main, "r2_client", fake_r2)
    monkeypatch.setenv("R2_PUBLIC_BASE_URL", "https://cdn.example.com")
    import importlib
    importlib.reload(main)

    subject = "itihas"
    docs = [FakeDoc(data={"questionHi": "Q1"})]
    fake_db = FakeDb({f"master_content/{subject}/items": docs})
    monkeypatch.setattr(main, "db", fake_db)

    def fake_verify(token):
        return {"uid": "u", "email": "a@b.com", "admin": True}
    monkeypatch.setattr(main.fb_auth, "verify_id_token", fake_verify)

    client = TestClient(main.app)
    client.post(
        "/v1/admin/import",
        headers={"Authorization": "Bearer fake"},
        json={"subjectId": subject, "items": [], "confirm": True},
    )

    # Assert manifest upload call was made
    put_calls = [c for c in fake_r2.put_object.call_args_list if c.kwargs.get("Key") == "packs/manifest.json"]
    assert put_calls, "manifest.json was not uploaded to R2"
    manifest_call = put_calls[-1]
    assert manifest_call.kwargs["ContentType"] == "application/json"
    # Body should be valid JSON
    body_bytes = manifest_call.kwargs["Body"]
    json.loads(body_bytes)


def test_admin_enrich_uses_gemini_when_available(monkeypatch):
    """admin_enrich should call Gemini and write explanations, not hardcoded template."""
    subject = "itihas"
    mcq_doc = FakeDoc(data={
        "questionHi": "राजस्थान की राजधानी क्या है?",
        "optionsHi": ["जयपुर","जोधपुर","कोटा","उदयपुर"],
        "correctIndex": 0,
        "explanationHi": "",  # needs enrichment
        "questionEn": "",
        "optionsEn": [],
        "explanationEn": "",
    })
    fake_db = FakeDb({f"master_content/{subject}/items": [mcq_doc]})
    monkeypatch.setattr(main, "db", fake_db)

    fake_model = MagicMock()
    fake_model.generate_content.return_value = MagicMock(
        text='{"explanationHi": "जयपुर राजस्थान की राजधानी है।", "questionEn": "What is the capital of Rajasthan?", "optionsEn": ["Jaipur","Jodhpur","Kota","Udaipur"], "explanationEn": "Jaipur is the capital."}'
    )
    monkeypatch.setattr(main.genai, "GenerativeModel", lambda *a, **k: fake_model)

    def fake_verify(token):
        return {"uid": "u", "email": "a@b.com", "admin": True}
    monkeypatch.setattr(main.fb_auth, "verify_id_token", fake_verify)

    client = TestClient(main.app)
    resp = client.post(
        "/v1/admin/enrich",
        headers={"Authorization": "Bearer fake"},
        json={"subjectId": subject},
    )
    assert resp.status_code == 200, resp.text
    body = resp.json()
    assert body["results"][subject]["enrichedCount"] >= 1

    # Verify the doc was updated with Gemini output (not the hardcoded "विस्तृत व्याख्या" template)
    updated = mcq_doc.to_dict()
    assert "जयपुर राजस्थान की राजधानी है" in updated.get("explanationHi", ""), updated
    assert updated.get("questionEn") == "What is the capital of Rajasthan?", updated


if __name__ == "__main__":
    import pytest
    sys.exit(pytest.main([__file__, "-v"]))
