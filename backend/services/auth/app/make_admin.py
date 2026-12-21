"""Promote (or demote) an existing account's superadmin flag.

Usage (from backend/services/auth):
    python -m app.make_admin someone@studio.com          # promote
    python -m app.make_admin someone@studio.com --revoke  # demote

It uses DATABASE_URL exactly like the API does, so it touches the same
database the running service is using.
"""

import sys

from . import models
from .database import Base, SessionLocal, engine


def main() -> None:
    if len(sys.argv) < 2:
        print("usage: python -m app.make_admin <email> [--revoke]")
        raise SystemExit(1)

    email = sys.argv[1].strip().lower()
    make_admin = "--revoke" not in sys.argv[2:]

    Base.metadata.create_all(bind=engine)

    with SessionLocal() as db:
        user = db.query(models.User).filter(models.User.email == email).first()
        if not user:
            print(f"no user with email: {email}")
            raise SystemExit(1)
        user.is_superadmin = make_admin
        db.commit()
        print(
            f"{'promoted' if make_admin else 'demoted'} "
            f"{email} (id={user.id}) -> is_superadmin={user.is_superadmin}"
        )


if __name__ == "__main__":
    main()
