# ============================================================
#  YOUR JOB: implement these 4 functions.
#  Run `pytest tests/test_security.py` until all tests pass.
#
#  Libraries you need (already installed):
#    passlib.context.CryptContext   -> password hashing
#    jwt (pyjwt)                    -> creating/decoding tokens
#    os / datetime                  -> reading env + expiry
#
#  Concept cheat sheet:
#  - hash_password: one-way scramble of the password (bcrypt).
#    NEVER store raw passwords. Same password -> different hash
#    every time (that's the salt, it's normal).
#  - verify_password: re-checks a raw password against a hash.
#  - create_access_token: a JWT = header.payload.signature.
#    We sign a small dict {"sub": user_id, "exp": ...} with
#    JWT_SECRET so anyone can READ it but no one can FORGE it.
#  - decode_token: verify signature + expiry, return the payload.
#    Raise jwt.PyJWTError (or subclass) if invalid/expired.
# ============================================================

import os
from datetime import datetime, timedelta, timezone

import jwt
from passlib.context import CryptContext

JWT_SECRET = os.getenv("JWT_SECRET", "dev-secret-change-me")
JWT_ALGORITHM = "HS256"
JWT_EXPIRES_MINUTES = int(os.getenv("JWT_EXPIRES_MINUTES", "60"))

pwd_context = CryptContext(schemes=["bcrypt"], deprecated="auto")


def hash_password(password: str) -> str:
    """Return a bcrypt hash of the raw password."""
    return pwd_context.hash(password)


def verify_password(raw_password: str, hashed_password: str) -> bool:
    """Return True only if raw_password matches hashed_password."""
    try:
        return pwd_context.verify(raw_password, hashed_password)
    except Exception:
        # Malformed/corrupt hash in the DB — treat as a failed check,
        # never crash the login route.
        return False


def create_access_token(user_id: int) -> str:
    """Return a signed JWT for this user, expiring in JWT_EXPIRES_MINUTES."""
    payload = {
        "sub": str(user_id),  # JWT spec: "sub" must be a string
        "exp": datetime.now(timezone.utc) + timedelta(minutes=JWT_EXPIRES_MINUTES),
    }
    return jwt.encode(payload, JWT_SECRET, algorithm=JWT_ALGORITHM)


def decode_token(token: str) -> dict:
    """Verify signature + expiry. Return the payload dict on success.

    Raise jwt.PyJWTError if the token is invalid or expired.
    """
    # pyjwt verifies "exp" automatically and raises
    # ExpiredSignatureError / InvalidSignatureError (both PyJWTError subclasses)
    return jwt.decode(token, JWT_SECRET, algorithms=[JWT_ALGORITHM])
