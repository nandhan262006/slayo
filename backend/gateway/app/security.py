# ============================================================
#  GATEWAY = the single public door of the microservices system.
#  Clients only ever talk to :8000. The gateway:
#    1. verifies JWTs (so services don't each have to)
#    2. forwards the request to the right internal service
#
#  YOUR JOB: implement verify_token() below.
#  The proxy itself already works — read forward_request().
# ============================================================

import os

import jwt as pyjwt
from fastapi import Request

JWT_SECRET = os.getenv("JWT_SECRET", "dev-secret-change-me")
JWT_ALGORITHM = "HS256"

# Public endpoints — everything else needs a valid Bearer token.
# /auth/google/* is the OAuth round-trip (browser + Google hit these).
PUBLIC_PATHS = {
    "/auth/register",
    "/auth/login",
    "/auth/google/login",
    "/auth/google/callback",
    "/auth/google/status",
    "/health",
}


def verify_token(token: str | None) -> dict:
    """Verify the JWT and return its payload.

    TODO (Phase 2 — but peek at it now):
      - if token is None -> raise HTTPException(401, "Not authenticated")
      - jwt.decode(token, JWT_SECRET, algorithms=[JWT_ALGORITHM])
        -> raises pyjwt.PyJWTError on bad/expired
           -> catch it and raise HTTPException(401, "Invalid token")
      - return the payload
    """
    raise NotImplementedError
