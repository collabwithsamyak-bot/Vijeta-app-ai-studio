import os
import sys
from pathlib import Path
from types import SimpleNamespace

import pytest
from fastapi.testclient import TestClient

BACKEND_DIR = Path(__file__).resolve().parent
if str(BACKEND_DIR) not in sys.path:
    sys.path.insert(0, str(BACKEND_DIR))

import main  # noqa: E402


class _FakeDocSnapshot:
    def __init__(self, doc_id, data):
        self.id = doc_id
        self._data = data
        self.exists = data is not None
        self.reference = None

    def to_dict(self):
        return dict(self._data) if self._data is not None else None


class _FakeBatch:
    def __init__(self, ops_log):
        self._ops = []
        self._ops_log = ops_log

    def set(self, doc_ref, data, merge=False):
        self._ops.append(("set", doc_ref, dict(data), merge))

    def commit(self):
        self._ops_log.append(len(self._ops))
        for _, doc_ref, data, merge in self._ops:
            doc_ref.set(data, merge=merge)
        self._ops.clear()


class _FakeDocRef:
    def __init__(self, store, path):
        self._store = store
        self._path = path

    def get(self):
        data = self._store.get(self._path)
        snap = _FakeDocSnapshot(self._path.split("/")[-1], data)
        snap.reference = self
        return snap

    def set(self, data, merge=False):
        if merge and self._path in self._store:
            merged = dict(self._store[self._path])
            merged.update(data)
            self._store[self._path] = merged
        else:
            self._store[self._path] = dict(data)

    def delete(self):
        self._store.pop(self._path, None)


class _FakeCollection:
    def __init__(self, store, prefix, where_filter=None, limit_n=None):
        self._store = store
        self._prefix = prefix
        self._where = where_filter
        self._limit = limit_n

    def document(self, doc_id):
        return _FakeDocRef(self._store, f"{self._prefix}/{doc_id}")

    def where(self, field, op, value):
        return _FakeCollection(self._store, self._prefix, (field, op, value), self._limit)

    def limit(self, n):
        return _FakeCollection(self._store, self._prefix, self._where, n)

    def stream(self):
        prefix = self._prefix + "/"
        depth = self._prefix.count("/") + 1
        results = []
        for k, v in list(self._store.items()):
            if k.startswith(prefix) and k.count("/") == depth:
                if self._where:
                    f, op, val = self._where
                    if op == "==" and v.get(f) != val:
                        continue
                doc_id = k.split("/")[-1]
                snap = _FakeDocSnapshot(doc_id, v)
                snap.reference = _FakeDocRef(self._store, k)
                results.append(snap)
                if self._limit and len(results) >= self._limit:
                    break
        return results


class _FakeFirestore:
    def __init__(self):
        self.store = {}
        self.batch_commit_sizes = []

    def collection(self, name):
        # Supports nested subcollections via document().collection()
        return _FakeCollectionWithSub(self.store, name)

    def batch(self):
        return _FakeBatch(self.batch_commit_sizes)


class _FakeDocWithSub(_FakeDocRef):
    def collection(self, name):
        return _FakeCollectionWithSub(self._store, f"{self._path}/{name}")


class _FakeCollectionWithSub(_FakeCollection):
    def document(self, doc_id):
        return _FakeDocWithSub(self._store, f"{self._prefix}/{doc_id}")

    def where(self, field, op, value):
        return _FakeCollectionWithSub(self._store, self._prefix, (field, op, value), self._limit)

    def limit(self, n):
        return _FakeCollectionWithSub(self._store, self._prefix, self._where, n)


@pytest.fixture
def fake_db(monkeypatch):
    db = _FakeFirestore()
    monkeypatch.setattr(main, "get_db", lambda: db)
    monkeypatch.setattr(main, "get_r2_client", lambda: None)
    monkeypatch.delenv("R2_PUBLIC_BASE_URL", raising=False)
    monkeypatch.delenv("ADMIN_BOOTSTRAP_EMAILS", raising=False)
    monkeypatch.delenv("GEMINI_API_KEY", raising=False)
    main._genai_client = None
    return db


def test_manifest_returns_default_when_missing(fake_db):
    client = TestClient(main.app)
    resp = client.get("/v1/manifest")
    assert resp.status_code == 200
    body = resp.json()
    assert body["manifestVersion"] == 1
    assert body["packs"] == {}


def test_verify_admin_rejects_non_admin_even_for_former_bootstrap_email(fake_db, monkeypatch):
    monkeypatch.setattr(main, "ensure_firebase_initialized", lambda: None)
    monkeypatch.setattr(
        main.fb_auth,
        "verify_id_token",
        lambda token: {"uid": "u1", "email": "its4samyak@gmail.com", "email_verified": True},
    )
    client = TestClient(main.app)
    resp = client.post(
        "/v1/admin/packs/rebuild?subject_id=itihas",
        headers={"Authorization": "Bearer valid-non-admin-token"},
    )
    assert resp.status_code == 403


def test_admin_import_dry_run_and_chunked_commit(fake_db):
    main.app.dependency_overrides[main.verify_admin] = lambda: {"uid": "admin1", "admin": True}
    try:
        client = TestClient(main.app)
        items = [
            {
                "questionHi": f"राजस्थान प्रश्न {i}?",
                "optionsHi": ["अ", "ब", "स", "द"],
                "correctIndex": 0,
                "explanationHi": f"व्याख्या {i}",
            }
            for i in range(520)
        ]

        dry = client.post(
            "/v1/admin/import",
            json={"subjectId": "history", "items": items, "confirm": False},
        )
        assert dry.status_code == 200
        assert dry.json()["status"] == "dry_run"
        assert dry.json()["subjectId"] == "itihas"
        assert dry.json()["newCount"] == 520

        committed = client.post(
            "/v1/admin/import",
            json={"subjectId": "history", "items": items, "confirm": True},
        )
        assert committed.status_code == 200
        assert committed.json()["publishedCount"] == 520
        assert fake_db.batch_commit_sizes == [450, 70]
        assert committed.json()["pack"]["mcqsCount"] == 520
    finally:
        main.app.dependency_overrides.clear()


def test_admin_reports_defaults_to_open_and_resolves(fake_db):
    main.app.dependency_overrides[main.verify_admin] = lambda: {"uid": "admin1", "admin": True}
    try:
        fake_db.store["question_reports/r1"] = {
            "mcqId": "q1",
            "subjectId": "itihas",
            "reason": "गलत उत्तर",
            "status": "OPEN",
        }
        fake_db.store["question_reports/r2"] = {
            "mcqId": "q2",
            "subjectId": "itihas",
            "reason": "पुराना",
            "status": "RESOLVED",
        }
        client = TestClient(main.app)
        resp = client.get("/v1/admin/reports")
        assert resp.status_code == 200
        reports = resp.json()["reports"]
        assert len(reports) == 1
        assert reports[0]["id"] == "r1"

        res = client.post(
            "/v1/admin/reports/r1/resolve",
            json={"mcqUpdates": {}, "resolutionNote": "Fixed"},
        )
        assert res.status_code == 200
        assert fake_db.store["question_reports/r1"]["status"] == "RESOLVED"
    finally:
        main.app.dependency_overrides.clear()


def test_submit_quiz_computes_net_score_and_no_fake_percentile(fake_db):
    main.app.dependency_overrides[main.verify_firebase_token] = lambda: {"uid": "student1"}
    try:
        client = TestClient(main.app)
        resp = client.post(
            "/v1/quiz/submit",
            json={
                "attemptId": "att_1",
                "subjectId": "bhugol",
                "topicHi": "नदियाँ",
                "correctCount": 10,
                "incorrectCount": 3,
                "skippedCount": 2,
                "timeConsumedSeconds": 180,
                "answers": {"q1": 0, "q2": 4},
                "mistakes": [],
            },
        )
        assert resp.status_code == 200
        data = resp.json()
        assert data["netScore"] == 18.0
        assert data["percentile"] is None
    finally:
        main.app.dependency_overrides.clear()


def test_grounded_ai_requires_gemini_key_and_valid_subject(fake_db):
    main.app.dependency_overrides[main.verify_admin] = lambda: {"uid": "admin1", "admin": True}
    try:
        client = TestClient(main.app)
        bad_subj = client.post(
            "/v1/admin/ai/current-affairs-ground",
            json={"subjectId": "unknown_subject", "topicHi": "बजट"},
        )
        assert bad_subj.status_code == 400

        no_key = client.post(
            "/v1/admin/ai/current-affairs-ground",
            json={"subjectId": "itihas", "topicHi": "मेवाड़"},
        )
        assert no_key.status_code == 503
    finally:
        main.app.dependency_overrides.clear()


def test_grounded_ai_writes_queue_when_gemini_returns_valid_json(fake_db, monkeypatch):
    main.app.dependency_overrides[main.verify_admin] = lambda: {"uid": "admin1", "admin": True}
    fake_ai = SimpleNamespace(
        models=SimpleNamespace(
            generate_content=lambda **kwargs: SimpleNamespace(
                text='[{"questionHi":"मेवाड़ प्रजामंडल की स्थापना कब हुई?","optionsHi":["1938","1934","1942","1931"],"correctIndex":0,"explanationHi":"24 अप्रैल 1938 को माणिक्यलाल वर्मा ने स्थापना की।","topicHi":"प्रजामंडल"}]',
                candidates=[],
            )
        )
    )
    monkeypatch.setattr(main, "get_genai_client", lambda: fake_ai)
    try:
        client = TestClient(main.app)
        resp = client.post(
            "/v1/admin/ai/current-affairs-ground",
            json={"subjectId": "itihas", "topicHi": "प्रजामंडल", "count": 1},
        )
        assert resp.status_code == 200
        body = resp.json()
        assert body["generatedCount"] == 1
        assert body["items"][0]["subjectId"] == "itihas"
    finally:
        main.app.dependency_overrides.clear()
