from datetime import datetime, timezone

import jwt
from fastapi import APIRouter, Depends, HTTPException, status
from fastapi.responses import RedirectResponse
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from sqlalchemy import func
from sqlalchemy.orm import Session

from . import google_auth, models, schemas, security
from .database import get_db

router = APIRouter()

bearer = HTTPBearer(auto_error=False)


# ------------------------------------------------------------------
# Working reference implementation — read it, it teaches the pattern.
# ------------------------------------------------------------------
@router.post("/register", response_model=schemas.UserOut, status_code=201)
def register(payload: schemas.UserCreate, db: Session = Depends(get_db)):
    exists = db.query(models.User).filter(models.User.email == payload.email).first()
    if exists:
        raise HTTPException(status.HTTP_409_CONFLICT, "Email already registered")

    user = models.User(
        email=payload.email,
        hashed_password=security.hash_password(payload.password),
        studio_name=payload.studio_name,
    )
    db.add(user)
    db.commit()
    db.refresh(user)
    return user


@router.post("/login", response_model=schemas.Token)
def login(payload: schemas.UserLogin, db: Session = Depends(get_db)):
    user = db.query(models.User).filter(models.User.email == payload.email).first()
    if not user or not security.verify_password(payload.password, user.hashed_password):
        # Same vague error for both cases (don't tell attackers which one failed)
        raise HTTPException(status.HTTP_401_UNAUTHORIZED, "Invalid credentials")
    return schemas.Token(access_token=security.create_access_token(user.id))


# ------------------------------------------------------------------
# YOUR JOB: get_current_user
# ------------------------------------------------------------------
def get_current_user(
    credentials: HTTPAuthorizationCredentials | None = Depends(bearer),
    db: Session = Depends(get_db),
) -> models.User:
    """Dependency that turns `Authorization: Bearer <token>` into a User row.

    1. No credentials -> 401 "Not authenticated"
    2. decode_token raises jwt.PyJWTError on bad/expired -> 401 "Invalid token"
    3. payload["sub"] is the user id as a STRING -> int() it
       (malformed sub raises ValueError -> 401)
    4. User missing from db -> 401
    5. return the user
    """
    if credentials is None:
        raise HTTPException(status.HTTP_401_UNAUTHORIZED, "Not authenticated")

    try:
        payload = security.decode_token(credentials.credentials)
        user_id = int(payload["sub"])
    except jwt.PyJWTError:
        raise HTTPException(status.HTTP_401_UNAUTHORIZED, "Invalid token")
    except (ValueError, KeyError):
        raise HTTPException(status.HTTP_401_UNAUTHORIZED, "Invalid token")

    user = db.get(models.User, user_id)
    if not user:
        raise HTTPException(status.HTTP_401_UNAUTHORIZED, "Invalid token")
    return user


@router.get("/me", response_model=schemas.UserOut)
def me(user: models.User = Depends(get_current_user)):
    return user


# ------------------------------------------------------------------
# Superadmin — list users, delete users, dashboard stats.
# Guarded by is_superadmin, checked live from the DB on every request
# (so revoking access takes effect immediately, no re-login needed).
# ------------------------------------------------------------------
def get_current_superadmin(
    user: models.User = Depends(get_current_user),
) -> models.User:
    if not user.is_superadmin:
        raise HTTPException(status.HTTP_403_FORBIDDEN, "Superadmin only")
    return user


@router.get("/admin/users", response_model=list[schemas.UserOut])
def admin_list_users(
    admin: models.User = Depends(get_current_superadmin),
    db: Session = Depends(get_db),
):
    return db.query(models.User).order_by(models.User.id).all()


@router.delete("/admin/users/{user_id}", status_code=204)
def admin_delete_user(
    user_id: int,
    admin: models.User = Depends(get_current_superadmin),
    db: Session = Depends(get_db),
):
    if user_id == admin.id:
        raise HTTPException(status.HTTP_400_BAD_REQUEST, "You can't delete your own account")
    user = db.get(models.User, user_id)
    if not user:
        raise HTTPException(status.HTTP_404_NOT_FOUND, "User not found")
    db.delete(user)
    db.commit()
    return None


@router.get("/admin/stats")
def admin_stats(
    admin: models.User = Depends(get_current_superadmin),
    db: Session = Depends(get_db),
):
    now = datetime.now(timezone.utc)
    created = [row[0] for row in db.query(models.User.created_at).all()]
    return {
        "total_users": len(created),
        "total_studios": db.query(
            func.count(func.distinct(models.User.studio_name))
        )
        .filter(models.User.studio_name != "")
        .scalar()
        or 0,
        "admins": db.query(func.count(models.User.id))
        .filter(models.User.is_superadmin.is_(True))
        .scalar()
        or 0,
        "joined_this_month": sum(
            1 for c in created if c and c.year == now.year and c.month == now.month
        ),
    }


# ------------------------------------------------------------------
# Google OAuth 2.0 — sign in / sign up with a Google account.
# See app/google_auth.py for the flow and required env vars.
# ------------------------------------------------------------------
@router.get("/google/status")
def google_status():
    return {"enabled": google_auth.google_configured()}


@router.get("/google/login")
def google_login():
    if not google_auth.google_configured():
        return RedirectResponse(google_auth.frontend_error("google_disabled"), 302)
    return RedirectResponse(google_auth.build_consent_redirect(), 302)


@router.get("/google/callback")
async def google_callback(
    code: str | None = None,
    state: str | None = None,
    error: str | None = None,
    db: Session = Depends(get_db),
):
    if error or not code or not google_auth.verify_state(state):
        return RedirectResponse(google_auth.frontend_error("google_failed"), 302)

    try:
        access_token = await google_auth.exchange_code(code)
        userinfo = await google_auth.fetch_userinfo(access_token)
    except Exception:
        return RedirectResponse(google_auth.frontend_error("google_failed"), 302)

    email = (userinfo.get("email") or "").lower()
    if not email or not userinfo.get("email_verified"):
        return RedirectResponse(google_auth.frontend_error("google_unverified"), 302)

    # Upsert: Google account = instant registration, no password ever set
    user = db.query(models.User).filter(models.User.email == email).first()
    if not user:
        user = models.User(
            email=email,
            hashed_password=google_auth.random_password(),
            studio_name=(userinfo.get("name") or "")[:120],
        )
        db.add(user)
        db.commit()
        db.refresh(user)

    token = security.create_access_token(user.id)
    return RedirectResponse(google_auth.frontend_redirect(token), 302)
