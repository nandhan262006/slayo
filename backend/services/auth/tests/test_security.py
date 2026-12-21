# These tests fail until YOU implement app/security.py.
# Run:  pytest tests/test_security.py -v

import os
import time

import jwt as pyjwt
import pytest

from app import security


def test_hash_is_not_plaintext():
    h = security.hash_password("sunny-wedding-2026")
    assert h != "sunny-wedding-2026"


def test_hash_is_bcrypt_format():
    h = security.hash_password("sunny-wedding-2026")
    assert h.startswith("$2")  # bcrypt hashes start with $2a/$2b/$2y


def test_same_password_different_hashes():
    # salt means identical passwords produce different hashes
    a = security.hash_password("same")
    b = security.hash_password("same")
    assert a != b


def test_verify_correct_password():
    h = security.hash_password("correct-horse")
    assert security.verify_password("correct-horse", h) is True


def test_verify_wrong_password():
    h = security.hash_password("correct-horse")
    assert security.verify_password("wrong-horse", h) is False


def test_token_decodes_to_user_id():
    token = security.create_access_token(42)
    payload = security.decode_token(token)
    assert payload["sub"] == "42"


def test_token_has_expiry():
    token = security.create_access_token(1)
    payload = security.decode_token(token)
    assert "exp" in payload
    assert payload["exp"] > time.time()


def test_tampered_token_rejected():
    token = security.create_access_token(1)
    tampered = token[:-4] + "0000"
    with pytest.raises(pyjwt.PyJWTError):
        security.decode_token(tampered)


def test_expired_token_rejected(monkeypatch):
    monkeypatch.setenv("JWT_EXPIRES_MINUTES", "-1")
    # reload the module constants the way your env-based code would read them
    import importlib

    importlib.reload(security)
    token = security.create_access_token(1)
    with pytest.raises(pyjwt.PyJWTError):
        security.decode_token(token)
    monkeypatch.setenv("JWT_EXPIRES_MINUTES", "60")
    importlib.reload(security)
