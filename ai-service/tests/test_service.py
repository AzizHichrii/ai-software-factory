import io

from docx import Document
from fastapi.testclient import TestClient

from app.main import app
from app.services import code_analysis, document_processing, evaluation

client = TestClient(app)
AUTH = {"X-Internal-Token": "dev-internal-token"}


def test_health_is_public_and_internal_routes_are_protected():
    assert client.get("/health").json() == {"status": "UP"}
    assert client.post("/internal/code-analysis", json={"files": {}}).status_code == 401
    assert client.post("/internal/code-analysis", json={"files": {}}, headers={"X-Internal-Token": "x"}).status_code == 401


def test_markdown_chunking_keeps_sections_and_overlap():
    text = "# Intro\n\n" + ("alpha " * 100) + "\n\n## Rules\n\n" + ("beta " * 100)
    chunks = document_processing.chunk([(text, None)], size=300, overlap=50)
    assert len(chunks) >= 3
    assert chunks[0]["section"] == "Intro"
    assert any(c["section"] == "Rules" for c in chunks)
    assert all(len(c["content"]) <= 300 + 60 for c in chunks)
    assert [c["index"] for c in chunks] == list(range(len(chunks)))


def test_extraction_endpoint_for_docx_and_rejections():
    doc = Document()
    doc.add_heading("Conventions", level=1)
    doc.add_paragraph("Les DTO ne doivent jamais exposer les entités.")
    buf = io.BytesIO()
    doc.save(buf)
    r = client.post("/internal/document-extraction", headers=AUTH,
                    files={"file": ("c.docx", buf.getvalue())}, data={"chunk_size": "500"})
    assert r.status_code == 200
    body = r.json()
    assert body["chunks"][0]["section"] == "Conventions"
    bad = client.post("/internal/document-extraction", headers=AUTH, files={"file": ("x.exe", b"MZ")})
    assert bad.status_code == 400
    fake_pdf = client.post("/internal/document-extraction", headers=AUTH, files={"file": ("x.pdf", b"not a pdf")})
    assert fake_pdf.status_code == 400


def test_code_analysis_rules():
    files = {
        "backend/src/main/java/A.java": 'class A { String password = "SuperSecret99"; void f(){ try{}catch(Exception e){} } }',
        "backend/src/main/resources/application.yml": "password: ${DB_PASSWORD:app}\n",
        "frontend/src/app/x.ts": "console.log('x'); el.innerHTML = y;",
        "backend/src/main/java/C.java": 'class C { void q(){ em.createNativeQuery("select * from t where id=" + id); } }',
    }
    result = code_analysis.analyze(files)
    rules = {(f["rule"], f["path"]) for f in result["findings"]}
    assert ("hardcoded-secret", "backend/src/main/java/A.java") in rules
    assert not any(f["path"].endswith("application.yml") and f["rule"] == "hardcoded-secret" for f in result["findings"])
    assert ("empty-catch", "backend/src/main/java/A.java") in rules
    assert ("unsafe-html", "frontend/src/app/x.ts") in rules
    assert ("sql-concatenation", "backend/src/main/java/C.java") in rules
    assert result["metrics"]["javaFiles"] == 2


def test_retrieval_metrics():
    out = evaluation.evaluate([
        {"question": "q1", "expected": ["a"], "retrieved": ["a", "b"]},
        {"question": "q2", "expected": ["c", "d"], "retrieved": ["b", "d", "c"]},
        {"question": "q3", "expected": ["z"], "retrieved": ["b"]},
    ], k=2)
    assert out["mrr"] == round((1 + 0.5 + 0) / 3, 4)
    assert out["recallAtK"] == round((1 + 0.5 + 0) / 3, 4)
    assert out["noRelevantResultRate"] == round(1 / 3, 4)
