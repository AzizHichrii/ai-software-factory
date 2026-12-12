import hmac

from fastapi import Header, HTTPException

from app.core.config import INTERNAL_TOKEN


def require_internal_token(x_internal_token: str | None = Header(default=None)) -> None:
    """Internal endpoints are only callable by the platform backend (shared secret header)."""
    if not x_internal_token or not hmac.compare_digest(x_internal_token, INTERNAL_TOKEN):
        raise HTTPException(status_code=401, detail="invalid internal token")
