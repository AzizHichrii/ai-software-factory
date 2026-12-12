"""Isolated execution of untrusted generated code (sections 3.8 H.3/H.5 and 12.3).

Each run: validate the archive -> create an ephemeral container (no network, non-root, CPU/memory/pids
limits, all capabilities dropped, no secrets mounted) -> copy the project in -> run the fixed command
-> enforce the time limit -> collect logs and reports -> always remove the container.
"""
import io
import os
import posixpath
import tarfile
import time
import xml.etree.ElementTree as ET
import zipfile

MAX_ZIP_BYTES = 20 * 1024 * 1024
MAX_UNCOMPRESSED = 60 * 1024 * 1024
MAX_ENTRIES = 3000
MAX_LOG_BYTES = 200_000

PROFILES = {
    "java": {
        "image": os.getenv("RUNNER_JAVA_IMAGE", "aif-runner-java:1"),
        "user": "1001:1001",
        "mem": "1536m",
        "command": ["sh", "-c", "mvn -o -B -Dstyle.color=never test"],
    },
    "node": {
        "image": os.getenv("RUNNER_NODE_IMAGE", "aif-runner-node:1"),
        "user": "1000:1000",
        "mem": "2g",
        "command": ["sh", "-c",
                    "ln -s /opt/deps/node_modules node_modules && npx ng build --configuration development "
                    "&& npx tsc -p tsconfig.spec.json --noEmit"],
    },
}


class InvalidArchive(ValueError):
    pass


def safe_members(zip_bytes: bytes) -> list[tuple[str, bytes]]:
    """Rejects zip bombs, absolute paths and path traversal (zip slip)."""
    if len(zip_bytes) > MAX_ZIP_BYTES:
        raise InvalidArchive("archive too large")
    try:
        archive = zipfile.ZipFile(io.BytesIO(zip_bytes))
    except zipfile.BadZipFile as exc:
        raise InvalidArchive("not a zip archive") from exc
    infos = [i for i in archive.infolist() if not i.is_dir()]
    if len(infos) > MAX_ENTRIES:
        raise InvalidArchive("too many files")
    if sum(i.file_size for i in infos) > MAX_UNCOMPRESSED:
        raise InvalidArchive("uncompressed content too large")
    members = []
    for info in infos:
        name = info.filename.replace("\\", "/")
        norm = posixpath.normpath(name)
        if name.startswith("/") or norm.startswith("..") or ":" in name.split("/")[0] or "\x00" in name:
            raise InvalidArchive(f"unsafe path {name!r}")
        members.append((norm, archive.read(info)))
    return members


def to_tar(members: list[tuple[str, bytes]], uid: int, gid: int) -> bytes:
    buf = io.BytesIO()
    with tarfile.open(fileobj=buf, mode="w") as tar:
        for name, data in members:
            info = tarfile.TarInfo(name=name)
            info.size = len(data)
            info.uid, info.gid = uid, gid
            info.mode = 0o644
            info.mtime = int(time.time())
            tar.addfile(info, io.BytesIO(data))
    return buf.getvalue()


def read_archive_files(stream) -> dict[str, bytes]:
    """Reads a tar stream returned by container.get_archive into {name: bytes}."""
    data = b"".join(stream)
    out = {}
    with tarfile.open(fileobj=io.BytesIO(data)) as tar:
        for m in tar.getmembers():
            if m.isfile():
                f = tar.extractfile(m)
                if f:
                    out[m.name] = f.read()
    return out


def parse_surefire(files: dict[str, bytes]) -> dict:
    total = failed = skipped = 0
    cases = []
    for name, data in files.items():
        if not (name.endswith(".xml") and "TEST-" in name):
            continue
        try:
            root = ET.fromstring(data)
        except ET.ParseError:
            continue
        for tc in root.iter("testcase"):
            total += 1
            status, message = "PASSED", None
            failure = tc.find("failure") if tc.find("failure") is not None else tc.find("error")
            if failure is not None:
                status, message = "FAILED", (failure.get("message") or failure.text or "")[:500]
                failed += 1
            elif tc.find("skipped") is not None:
                status = "SKIPPED"
                skipped += 1
            cases.append({"classname": tc.get("classname"), "name": tc.get("name"), "status": status, "message": message})
    return {"total": total, "passed": total - failed - skipped, "failed": failed, "skipped": skipped, "cases": cases[:500]}


def parse_jacoco(csv_bytes: bytes | None) -> dict:
    if not csv_bytes:
        return {}
    missed = covered = 0
    lines = csv_bytes.decode("utf-8", "replace").splitlines()
    header = lines[0].split(",") if lines else []
    try:
        mi, ci = header.index("LINE_MISSED"), header.index("LINE_COVERED")
    except ValueError:
        return {}
    for row in lines[1:]:
        cols = row.split(",")
        if len(cols) > max(mi, ci):
            missed += int(cols[mi])
            covered += int(cols[ci])
    return {"line": round(covered / (covered + missed), 4) if covered + missed else 0.0}


def run(client, kind: str, zip_bytes: bytes, timeout_seconds: int) -> dict:
    profile = PROFILES[kind]
    members = safe_members(zip_bytes)
    uid, gid = (int(x) for x in profile["user"].split(":"))
    container = client.containers.create(
        image=profile["image"],
        command=profile["command"],
        working_dir="/work",
        user=profile["user"],
        network_disabled=True,
        mem_limit=profile["mem"],
        memswap_limit=profile["mem"],
        nano_cpus=2_000_000_000,
        pids_limit=512,
        cap_drop=["ALL"],
        security_opt=["no-new-privileges"],
        environment={"NG_CLI_ANALYTICS": "false", "CI": "true", "MAVEN_OPTS": "-Xmx768m"},
        labels={"aif.runner": "1"},
    )
    started = time.time()
    timed_out = False
    try:
        container.put_archive("/work", to_tar(members, uid, gid))
        container.start()
        try:
            result = container.wait(timeout=timeout_seconds)
            exit_code = result.get("StatusCode", -1)
        except Exception:  # noqa: BLE001 - requests timeout
            timed_out = True
            container.kill()
            exit_code = -1
        duration_ms = int((time.time() - started) * 1000)
        log = container.logs(stdout=True, stderr=True, tail=4000).decode("utf-8", "replace")
        if len(log) > MAX_LOG_BYTES:
            log = "[...truncated...]\n" + log[-MAX_LOG_BYTES:]
        tests, coverage, compiled = None, {}, exit_code == 0
        if kind == "java":
            reports = _try_archive(container, "/work/target/surefire-reports")
            tests = parse_surefire(reports)
            jacoco = _try_archive(container, "/work/target/site/jacoco/jacoco.csv")
            coverage = parse_jacoco(next(iter(jacoco.values()), None))
            compiled = bool(_try_archive(container, "/work/target/test-classes")) and "COMPILATION ERROR" not in log
        status = "TIMEOUT" if timed_out else ("PASSED" if exit_code == 0 else "FAILED")
        return {"status": status, "exit_code": exit_code, "duration_ms": duration_ms, "timed_out": timed_out,
                "compiled": compiled and not timed_out, "log": log, "tests": tests, "coverage": coverage}
    finally:
        try:
            container.remove(force=True)
        except Exception:  # noqa: BLE001
            pass


def _try_archive(container, path: str) -> dict[str, bytes]:
    try:
        stream, _ = container.get_archive(path)
        return read_archive_files(stream)
    except Exception:  # noqa: BLE001 - path absent when the build failed early
        return {}
