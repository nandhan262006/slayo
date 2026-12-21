# Fails until gateway/app/security.py verify_token() is done (Phase 2).
# Run:  pytest tests/ -v   (from backend/gateway/)

import os

import jwt as pyjwt
import pytest
from fastapi import HTTPException

os.environ.setdefault("JWT_SECRET", "dev-secret-change-me")

from app.security import verify_token  # noqa: E402

SECRET = os.environ["JWT_SECRET"]


def _make_token(sub="7", minutes=60):
    import time

    return pyjwt.encode(
        {"sub": sub, "exp": int(time.time()) + minutes * 60},
        SECRET,
        algorithm="HS256",
    )


def test_valid_token_returns_payload():
    payload = verify_token(_make_token("7"))
    assert payload["sub"] == "7"


def test_missing_token_raises_401():
    with pytest.raises(HTTPException) as exc:
        verify_token(None)
    assert exc.value.status_code == 401


def test_garbage_token_raises_401():
    with pytest.raises(HTTPException) as exc:
        verify_token("not-a-jwt")
    assert exc.value.status_code == 401


def test_wrong_secret_raises_401():
    forged = pyjwt.encode({"sub": "1", "exp": 9999999999}, "other-secret", algorithm="HS256")
    with pytest.raises(HTTPException) as exc:
        verify_token(forged)
    assert exc.value.status_code == 401
