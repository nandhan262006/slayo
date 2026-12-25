# Deploy SLAYO — Netlify (frontend) + Render (backend) + Neon (Postgres + Auth)

Netlify hosts the Next.js frontend. The Spring Boot service (auth + galleries +
events) runs on Render. Postgres and Neon Auth live on Neon. Netlify proxies
`/api/spring-auth/*` to the Render URL via the Next.js rewrite; `/api/auth/*`
is handled by the Neon Auth route in `app/api/auth/[...path]`.

```
Browser ──► Netlify (Next.js)
              ├─ /api/auth/*        ──► Neon Auth (managed Better Auth)
              ├─ /api/spring-auth/* ──► Render (Spring Boot) ──► Neon Postgres
              ├─ /api/gallery/*     ──► Render
              └─ /api/events/*      ──► Render
```

## 1. Neon Postgres + Auth

Already provisioned in this repo (`.neon` points at `royal-salad-90054123`,
branch `production`). `neon deploy` writes `DATABASE_URL`,
`DATABASE_URL_UNPOOLED`, `NEON_AUTH_BASE_URL`, `NEON_AUTH_JWKS_URL` into `.env`.

Generate the app-only cookie secret locally (not injected by Neon):
```bash
openssl rand -base64 32   # -> NEON_AUTH_COOKIE_SECRET
```

## 2. Backend — Render

**Blueprint route:** Dashboard → New → Blueprint → connect this GitHub repo.
Render reads `render.yaml`, builds `backend-java/auth/Dockerfile`, and asks for
the `sync: false` values. Paste:
- `DATABASE_URL` → pooled Neon URL (copy from `.env` / Neon dashboard, strip surrounding quotes)
- `GOOGLE_CLIENT_ID` / `GOOGLE_CLIENT_SECRET`
- `GOOGLE_REDIRECT_URI` → `https://<service-name>.onrender.com/auth/google/callback`
- `FRONTEND_URL` → `https://slayo.netlify.app` (or `https://slayo.space` after domain setup)
- `SMTP_*`, `OTP_FROM`, `R2_*`, `GDRIVE_API_KEY`, `TOKEN_ENCRYPTION_KEY` as needed

`NeonDatabaseConfig` converts `DATABASE_URL` to JDBC automatically; an existing
`SPRING_DATASOURCE_URL` still overrides it.

Wait for deploy, then check:
```bash
curl https://<service-name>.onrender.com/health
# {"status":"ok","service":"auth"}
```
> Free tier sleeps after ~15 min idle (~50s cold start).

## 3. Frontend — Netlify

Netlify builds from git, so **commit and push** the repo first. Site settings →
Environment variables → add (build **and** runtime):
- `AUTH_SERVICE_URL` = `https://<service-name>.onrender.com` (no trailing slash)
- `NEON_AUTH_BASE_URL` = from `.env` / Neon dashboard
- `NEON_AUTH_JWKS_URL` = from `.env` / Neon dashboard
- `NEON_AUTH_COOKIE_SECRET` = your generated 32+ char secret

Then trigger a deploy. Rewrites bake `AUTH_SERVICE_URL` in at build time.

Add the custom domain `slayo.space` in Netlify later, then update
`FRONTEND_URL` on Render to `https://slayo.space` and redeploy.

## 4. Google OAuth console

Authorized redirect URI must exactly match Render's `GOOGLE_REDIRECT_URI`:
```
https://<service-name>.onrender.com/auth/google/callback
```
Keep the localhost URI for local dev.

## 5. Verify (live)

```bash
curl https://slayo.netlify.app/
curl https://slayo.netlify.app/api/auth/get-session        # 200 null when signed out
curl https://slayo.netlify.app/api/spring-auth/me          # 401 JSON when signed out
curl https://slayo.netlify.app/api/gallery/config          # {"drive":true,"r2":...}
curl -X POST https://slayo.netlify.app/api/spring-auth/register \
  -H 'Content-Type: application/json' \
  -d '{"email":"you@studio.com","password":"supersecret99","studio_name":"Your Studio"}'
```

## Troubleshooting

- **`/api/auth/get-session` 500 on Netlify** — `NEON_AUTH_COOKIE_SECRET` (or
  `NEON_AUTH_BASE_URL`) missing from the Netlify build/runtime env.
- **`/api/spring-auth/*` 404** — deployed bundle predates the rewrite rename;
  push and redeploy.
- **500 from `/api/gallery/config`** — `AUTH_SERVICE_URL` missing/wrong in
  Netlify or the Render service is cold/unreachable.
- **OAuth `redirect_uri_mismatch`** — URI in Google console must exactly match
  `GOOGLE_REDIRECT_URI`.
- **R2 uploads blocked by CORS** — Render's `FRONTEND_URL` must be the exact
  browser origin (scheme + host, no trailing slash); it is installed on startup.

## Not on Netlify

- Spring Boot service → Render/Fly/VPS (Docker in `backend-java/auth`)
- Postgres + Auth → Neon
- The Spring Boot gateway (`backend-java/gateway`) is optional/legacy.
