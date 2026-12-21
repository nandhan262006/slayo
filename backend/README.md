# Backend (Spring Boot)

The Python/FastAPI backend has been migrated to Spring Boot.

- Auth service (Spring Boot): `../backend-java/auth` (port `8001`)
- Gateway (Spring Boot): `../backend-java/gateway` (port `8000`)

## Run locally (Docker)

```bash
cd backend
docker compose up --build
```

Services:
- Gateway: `http://localhost:8000` (`/health`, proxies `/auth/*` to auth)
- Auth: `http://localhost:8001` (`/health`, `/auth/register`, `/auth/login`, `/auth/me`, Google OAuth, admin endpoints)
- Postgres: `localhost:5432` (db `slayo_auth`, user/pass `slayo`)

## Notes

- API contract is kept compatible with the previous FastAPI auth (`/auth/*`, JWT Bearer, `snake_case` JSON).
- `JWT_SECRET` must be the same for gateway and auth.
- The old FastAPI code is still present under `backend/services/auth` and `backend/gateway` for reference.
