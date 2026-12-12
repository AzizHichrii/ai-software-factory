import io
import zipfile

import pytest
from fastapi.testclient import TestClient

from app import sandbox
from app.main import app


def make_zip(entries: dict[str, bytes]) -> bytes:
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w") as z:
        for name, data in entries.items():
            z.writestr(name, data)
    return buf.getvalue()


@pytest.mark.parametrize("name", ["../evil.sh", "/etc/passwd", "a/../../b", "C:/x"])
def test_rejects_unsafe_paths(name):
    with pytest.raises(sandbox.InvalidArchive):
        sandbox.safe_members(make_zip({name: b"x"}))


def test_accepts_normal_project_and_builds_tar():
    members = sandbox.safe_members(make_zip({"pom.xml": b"<project/>", "src/main/A.java": b"class A{}"}))
    tar = sandbox.to_tar(members, 1001, 1001)
    files = sandbox.read_archive_files([tar])
    assert files["src/main/A.java"] == b"class A{}"


def test_parses_surefire_and_jacoco():
    xml = b"""<testsuite><testcase classname="A" name="ok"/><testcase classname="A" name="ko">
    <failure message="boom"/></testcase><testcase classname="A" name="skip"><skipped/></testcase></testsuite>"""
    result = sandbox.parse_surefire({"surefire-reports/TEST-A.xml": xml})
    assert (result["total"], result["passed"], result["failed"], result["skipped"]) == (3, 1, 1, 1)
    csv = b"GROUP,PACKAGE,CLASS,INSTRUCTION_MISSED,INSTRUCTION_COVERED,BRANCH_MISSED,BRANCH_COVERED,LINE_MISSED,LINE_COVERED\n" \
          b"g,p,A,0,0,0,0,2,8\n"
    assert sandbox.parse_jacoco(csv) == {"line": 0.8}


def test_run_endpoint_requires_token_and_valid_kind():
    client = TestClient(app)
    z = make_zip({"a.txt": b"x"})
    assert client.post("/run", data={"kind": "java"}, files={"file": ("p.zip", z)}).status_code == 401
    r = client.post("/run", data={"kind": "python"}, files={"file": ("p.zip", z)},
                    headers={"X-Internal-Token": "dev-internal-token"})
    assert r.status_code == 400
