# Deploy SLAYO — Netlify (frontend) + Render (auth) + Neon (Postgres)

Netlify hosts the Next.js frontend. The auth backend is a Spring Boot service on
Render. Postgres lives on Neon. Netlify proxies `/api/auth/*` to the Render URL
via the Next.js rewrite, so the browser only ever talks to your Netlify domain.

```
Browser ──► Netlify (Next.js)
              └─ /api/auth/* ──► Render (Spring Boot auth) ──► Neon (Postgres)
```

## 1. Postgres — Neon (free)

1. https://neon.tech → create project → copy the connection string:
   `postgresql://USER:PASS@ep-xxx.aws.neon.tech/neondb?sslmode=require`
2. Keep it for step 2. JPA auto-creates/updates the `users` table on boot.

## 2. Auth service — Render (free)

**Blueprint route (easiest):** Dashboard → New → Blueprint → pick this repo.
Render reads `render.yaml`, builds `backend-java/auth/Dockerfile`, and asks
for the `sync: false` values. Paste:
- `SPRING_DATASOURCE_URL` → `jdbc:postgresql://.../neondb?sslmode=require`
- `SPRING_DATASOURCE_USERNAME` / `SPRING_DATASOURCE_PASSWORD`
- `GOOGLE_CLIENT_ID` / `GOOGLE_CLIENT_SECRET`
- `GOOGLE_REDIRECT_URI` → `https://<service-name>.onrender.com/auth/google/callback`
- `FRONTEND_URL` → `https://slayo.space` (our domain; set after step 3)

**Manual route:** New → Web Service → repo → Root Directory
`backend-java/auth`, Runtime **Docker**, plan Free, health check `/health`,
same env vars, plus `JWT_SECRET` = a long random string.

Wait for the deploy, then check:
```bash
curl https://<service-name>.onrender.com/health
# {"status":"ok","service":"auth"}
```
> Free tier sleeps after ~15 min idle — first request after that takes ~50s.

## 3. Frontend — Netlify (free)

1. https://app.netlify.com → Add new site → Import from Git → pick this repo.
2. Build command `npm run build`, publish `.next` (already in `netlify.toml`).
3. Site settings → Environment variables → add:
   - `AUTH_SERVICE_URL` = `https://<service-name>.onrender.com`
4. Add the custom domain `slayo.space` in Netlify (Site settings → Domain
   management) and point DNS per its instructions. `FRONTEND_URL` on Render
   stays `https://slayo.space`, and redeploy the Render service.

## 4. Google OAuth console

Google Cloud console → Credentials → your OAuth client → **Authorized redirect
URIs** → add:
```
https://<service-name>.onrender.com/auth/google/callback
```
Keep the localhost URI too for local dev. Save. (Changes can take a minute.)

## 5. Verify

```bash
# health
curl https://slayo.space/api/auth/google/status      # {"enabled":true}
# register + login through the Netlify proxy
curl -X POST https://slayo.space/api/auth/register \
  -H 'Content-Type: application/json' \
  -d '{"email":"you@studio.com","password":"supersecret99","studio_name":"Your Studio"}'
```
Then open `/login` and try both the password form and **Continue with Google**.

## Troubleshooting

- **`/api/auth/*` 404 on Netlify** — the Next rewrite didn't proxy. Add a literal
  proxy redirect to `netlify.toml` (Netlify proxy redirects don't use functions):
  ```toml
  [[redirects]]
    from = "/api/auth/*"
    to = "https://<service-name>.onrender.com/auth/:splat"
    status = 200
    force = true
  ```
- **500 from Netlify build** — check `AUTH_SERVICE_URL` is set in the build env.
- **OAuth `redirect_uri_mismatch`** — the URI in Google console must exactly
  match `GOOGLE_REDIRECT_URI` (scheme + host + path, no trailing slash).
- **Login fails after render sleep** — expected cold start; retry.

## Not on Netlify

- Spring Boot services (auth/events/gallery/…) → Render/Fly/VPS
- Postgres → Neon/Supabase (Netlify has no managed Postgres)
- The Spring Boot gateway (`backend-java/gateway`) can be used in prod; point
  `AUTH_SERVICE_URL`/rewrites at the gateway once deployed.
