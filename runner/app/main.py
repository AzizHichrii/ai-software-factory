"""Runner service: the only component allowed to talk to the Docker daemon. It is internal-only."""
import hmac
import os

from fastapi import Depends, FastAPI, File, Form, Header, HTTPException, UploadFile

from app import sandbox

TOKEN = os.getenv("INTERNAL_TOKEN", "dev-internal-token")
MAX_TIMEOUT = int(os.getenv("RUNNER_MAX_TIMEOUT", "900"))

app = FastAPI(title="AI Software Factory - isolated runner", version="1.0.0")
_client = None


def docker_client():
    global _client
    if _client is None:
        import docker
        _client = docker.from_env(timeout=MAX_TIMEOUT + 60)
    return _client


def require_token(x_internal_token: str | None = Header(default=None)) -> None:
    if not x_internal_token or not hmac.compare_digest(x_internal_token, TOKEN):
        raise HTTPException(status_code=401, detail="invalid internal token")


@app.get("/health")
def health() -> dict:
    images = {}
    try:
        client = docker_client()
        for kind, profile in sandbox.PROFILES.items():
            try:
                client.images.get(profile["image"])
                images[kind] = "present"
            except Exception:  # noqa: BLE001
                images[kind] = "missing"
        return {"status": "UP", "images": images}
    except Exception as exc:  # noqa: BLE001
        return {"status": "DEGRADED", "error": type(exc).__name__}


@app.post("/run", dependencies=[Depends(require_token)])
async def run(kind: str = Form(...), timeout_seconds: int = Form(600), file: UploadFile = File(...)) -> dict:
    if kind not in sandbox.PROFILES:
        raise HTTPException(status_code=400, detail="kind must be java or node")
    data = await file.read(sandbox.MAX_ZIP_BYTES + 1)
    try:
        sandbox.safe_members(data)
    except sandbox.InvalidArchive as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc
    timeout = max(30, min(timeout_seconds, MAX_TIMEOUT))
    try:
        return sandbox.run(docker_client(), kind, data, timeout)
    except sandbox.InvalidArchive as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc
