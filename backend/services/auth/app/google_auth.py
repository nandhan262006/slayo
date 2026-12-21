# ============================================================
#  Google OAuth 2.0 (Authorization Code flow) for studio logins.
#
#  Flow:
#    browser -> GET /auth/google/login        -> 302 to Google consent
#    Google  -> GET /auth/google/callback     -> code exchange + userinfo
#             -> upsert user -> 302 to FRONTEND_URL with our JWT in
#                the URL fragment (#token=...) — fragments are never
#                sent to any server, so the JWT stays browser-side.
#
#  Config (env):
#    GOOGLE_CLIENT_ID / GOOGLE_CLIENT_SECRET  from Google Cloud console
#      (OAuth client, type "Web application",
#       redirect URI = GOOGLE_REDIRECT_URI below)
#    GOOGLE_REDIRECT_URI  public callback URL (default :8001 dev)
#    FRONTEND_URL         where to send the user back (default :3000)
# ============================================================

import os
import secrets
from urllib.parse import urlencode

import httpx
import jwt

from .security import JWT_ALGORITHM, JWT_SECRET, hash_password

GOOGLE_CLIENT_ID = os.getenv("GOOGLE_CLIENT_ID", "")
GOOGLE_CLIENT_SECRET = os.getenv("GOOGLE_CLIENT_SECRET", "")
GOOGLE_REDIRECT_URI = os.getenv(
    "GOOGLE_REDIRECT_URI", "http://localhost:8001/auth/google/callback"
)
FRONTEND_URL = os.getenv("FRONTEND_URL", "http://localhost:3000")

AUTH_ENDPOINT = "https://accounts.google.com/o/oauth2/v2/auth"
TOKEN_ENDPOINT = "https://oauth2.googleapis.com/token"
USERINFO_ENDPOINT = "https://www.googleapis.com/oauth2/v3/userinfo"

STATE_EXPIRES_MINUTES = 5


def google_configured() -> bool:
    return bool(GOOGLE_CLIENT_ID and GOOGLE_CLIENT_SECRET)


def random_password() -> str:
    """Unusable password for Google-only accounts (never stored raw)."""
    return hash_password(secrets.token_urlsafe(32))


def build_consent_redirect() -> str:
    """Signed short-lived state = CSRF protection for the OAuth round-trip."""
    state = jwt.encode(
        {"n": secrets.token_hex(16), "exp": _state_exp()},
        JWT_SECRET,
        algorithm=JWT_ALGORITHM,
    )
    params = {
        "client_id": GOOGLE_CLIENT_ID,
        "redirect_uri": GOOGLE_REDIRECT_URI,
        "response_type": "code",
        "scope": "openid email profile",
        "state": state,
        "prompt": "select_account",
    }
    return f"{AUTH_ENDPOINT}?{urlencode(params)}"


def _state_exp():
    from datetime import datetime, timedelta, timezone

    return datetime.now(timezone.utc) + timedelta(minutes=STATE_EXPIRES_MINUTES)


def verify_state(state: str | None) -> bool:
    if not state:
        return False
    try:
        jwt.decode(state, JWT_SECRET, algorithms=[JWT_ALGORITHM])
        return True
    except jwt.PyJWTError:
        return False


async def exchange_code(code: str) -> str:
    """Trade the one-time auth code for a Google access token."""
    data = {
        "code": code,
        "client_id": GOOGLE_CLIENT_ID,
        "client_secret": GOOGLE_CLIENT_SECRET,
        "redirect_uri": GOOGLE_REDIRECT_URI,
        "grant_type": "authorization_code",
    }
    async with httpx.AsyncClient(timeout=15.0) as client:
        res = await client.post(TOKEN_ENDPOINT, data=data)
        res.raise_for_status()
        return res.json()["access_token"]


async def fetch_userinfo(access_token: str) -> dict:
    """Google identity: sub, email, email_verified, name."""
    async with httpx.AsyncClient(timeout=15.0) as client:
        res = await client.get(
            USERINFO_ENDPOINT, headers={"Authorization": f"Bearer {access_token}"}
        )
        res.raise_for_status()
        return res.json()


def frontend_redirect(token: str) -> str:
    return f"{FRONTEND_URL}/studio#token={token}"


def frontend_error(reason: str) -> str:
    return f"{FRONTEND_URL}/login?error={reason}"
