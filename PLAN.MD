# SLAYO — Reliable Launch Plan

**Goal:** Launch the built product (auth + galleries + live wedding events) with the
most reliable gallery/event delivery we can ship fast, plus a scoped "sexier" polish pass.

**Timeline:** 6–7 calendar days of focused work. Owner account setup runs in parallel
(~2–3 hours total, spread across the week).

**Decisions locked in:**

- Scope: launch the built product + polish. Full marketed suite (face-match guest
  delivery, WhatsApp, Beam/ReelIt/culling) is a later phase — it is copy-only today.
- Reliability budget: paid always-on Render (~$7/mo Starter) for the auth service only.
  Neon + Netlify stay free. Free Render sleeps after ~15 min idle (~50s cold start) —
  unacceptable on a wedding morning.
- Storage: Cloudflare R2 primary, served via R2/CDN links (presigned GET for protected
  galleries). Google Drive stays as an import source for events, not the delivery path.
- Event access: draft by default (unpublished), optional password + expiry per event.
  QR/instant guest access still works once published.
- Credentials: owner creates accounts step-by-step (checklist in Phase 3).

**Target architecture:**

```
Browser → Netlify (Next.js frontend)
            ├─ /api/* ( rewrites ) ──► Render paid (Spring Boot auth/gallery/events)
            │                              ├─► Neon Postgres
            │                              ├─► Cloudflare R2 (objects + presigned URLs)
            │                              └─► Google Drive API (event sync import only)
            └─ guest <img> ──► R2 / CDN directly (NOT through Java)
```

Key reliability principle: **the Java service returns URLs, it does not proxy image bytes.**

---

## Current state (audit baseline)

| Area | Completion | Notes |
|---|---|---|
| Frontend | ~65% | All routes exist (marketing, login/OTP/Google, studio, galleries, events, admin, public galleries). Gaps are funnel/account-lifecycle + polish, not missing pages. |
| Gallery delivery | ~55% | CRUD + R2 presigned upload + password + publish work. But: every image proxied as `byte[]` through Java, no CDN, thumbnails regenerated per request, R2 prefix re-listed per image, no pagination, password stored plaintext and reused as cookie value, Drive galleries leak direct Google URLs (password bypass). |
| Event delivery | ~55% | Best data model: idempotent Drive→R2 sync with retries, real pagination. But: no password/expiry/published gate, guessable slugs, public even mid-sync, serial whole-file sync (RAM), no notifications, **zero tests** on sync. |
| Auth | ~68% | OTP (HMAC, attempt cap, rate limits), BCrypt, Google login + Drive OAuth with encrypted tokens. Docked for: no refresh/revocation, token in URL fragment/localStorage, in-memory OAuth state, synchronous swallowed SMTP failures, silent H2 fallback if datasource env is blank. |

Other known gaps: pricing CTAs loop to `/faq` instead of login, no forgot-password
flow, no `loading/error/not-found` UI, gallery-view client fallback spins forever on
fetch failure, Topbar always shows "Sign in" even when logged in, landing copy still
says "college study rebuild", no favicon/OG image, gateway service is not deployed
(skip at launch — direct Next→auth rewrites are simpler; do not run two sleepers).

---

## Phase 1 — Reliable delivery core (backend, Days 1–4)

### Day 1: Fail-fast prod config + deployment knobs

- [ ] Upgrade Render auth from `plan: free` to paid always-on (`render.yaml`)
- [ ] Prod profile must **fail fast** if `SPRING_DATASOURCE_URL` is blank/wrong
      (remove silent local-H2 fallback in prod; blank env currently boots an empty
      ephemeral H2 and loses all data)
- [ ] Add `TOKEN_ENCRYPTION_KEY` to `render.yaml` (currently unset; silently defaults
      to `JWT_SECRET` — rotating it orphans all stored Drive refresh tokens)
- [ ] Require SMTP in prod: never console-log OTP codes when `SMTP_HOST` is set
      incorrectly/blank; OTP send failures must surface, not be swallowed
- [ ] Deep `/health` endpoint: check DB + R2 connectivity (today it's a static
      `{"status":"ok"}` — a broken DB still reports healthy)
- [ ] Add `backend-java/auth/.dockerignore` (`.env`, `target/`, `*.db` currently sent
      in build context)
- [ ] Fix `backend/docker-compose.yml` env drift (missing R2/SMTP/OTP/token vars) or
      explicitly document compose as local-dev-only

### Day 2: Stop proxying bytes — R2/CDN delivery

- [ ] Open galleries/events: serve images from R2 public domain / CDN custom domain
      (e.g. `images.slayo.space` CNAME) — browser loads R2 directly
- [ ] Password-protected galleries: short-lived **presigned GET** URLs (5–15 min);
      Java returns URLs/redirects only
- [ ] Delete the `byte[]` proxy paths in gallery + event image endpoints
- [ ] Pre-generate derivatives at upload/sync time and store in R2:
      thumb 800w + view 1600w (WebP); delete per-request `ImageIO` thumbnailing
      (HEIC/AVIF decode failures currently silently serve multi-MB originals)

### Day 3: Access control + pagination

- [ ] Hash gallery passwords (BCrypt); unlock cookie becomes a **signed, expiring
      token** — never the plaintext password
- [ ] Random suffix on public gallery + event slugs (kill guessable `/g/smith-wedding`)
- [ ] Events: add `published` (default **false**/draft), optional `passwordHash`,
      optional `expiresAt`; gate public meta/photos/images on
      published + not-expired; half-imported events stay private until published
- [ ] Gallery photos: listing cache (mirror the Drive 2-min cache for R2) +
      pagination on the photos API (events already paginate via DB `Page`;
      galleries currently return the full list — slice the cached list for launch,
      photo table is a week-2 item)
- [ ] Fix `photoCount` drift between snapshot count and live list

### Day 4: Event sync hardening

- [ ] Stream Drive → R2 (temp file / multipart copy) — no whole-file `byte[]` in heap
- [ ] Enforce max file size: oversized files are skipped + marked, not crashed on
- [ ] Bind content-length + content-type into R2 presigned PUTs (uploads currently
      validated only after the fact)
- [ ] Async "sync complete / sync failed" email to studio (outbox/async, not inside
      the request transaction)
- [ ] Expose Drive disconnect endpoint (service method exists, no route)

### Day 5 (backend half): Tests for the critical paths

- [ ] Event sync: idempotency (re-sync skips unchanged), retry, delete-mid-sync cleanup
- [ ] Public gating: unpublished/expired/passworded event + gallery reads
- [ ] Unlock token issue/verify/expiry; presigned delivery URL shape
- [ ] Pagination boundaries (empty, exact page size, beyond end)
- [ ] Run `./mvnw test` in `backend-java/auth` — must be green before deploy

---

## Phase 2 — "Sexier" polish, scoped (frontend, Days 3–5, overlaps Phase 1)

Fastest credible upgrade: extend the existing editorial gallery design system to
landing + studio instead of inventing a new one. No new features beyond fixes below.

- [ ] Marketing/studio adopt gallery fonts (Fraunces display + Inter via
      `next/font`, already used in `app/(gallery)/layout.tsx`) and tokens;
      keep the polished event-card/modal CSS as the studio baseline
- [ ] Compress landing PNGs in `public/` (2–3 MB each) via `next/image`
      (+ add `images.remotePatterns` only if remote images move to `next/image`)
- [ ] Add favicon/app-icon + OG image; real metadata titles per section
- [ ] Add `loading.tsx`, `error.tsx`, `not-found.tsx` (gallery pages currently
      conflate backend outage with missing slug → `notFound()`)
- [ ] Fix gallery-view client fallback: failed fetch shows an error/retry state,
      not infinite "Loading…"
- [ ] Topbar reflects logged-in state (avatar/menu → studio, sign-out)
- [ ] Pricing CTAs → `/login` (today: `/faq` dead loop); plan card on studio
      overview should not hardcode a fake plan
- [ ] Forgot/reset password flow (backend endpoint + UI) — required for a
      launchable account system
- [ ] Honest copy pass: remove "college study rebuild" text, real contact email,
      footer product links anchor to real sections, marketed-but-unbuilt
      features (Beam/ReelIt/face-match/WhatsApp) marked "coming soon"
- [ ] Studio galleries: allow editing client/title/access-code/source after
      creation (today only template + published patch)
- [ ] Verify `npm run build` green (incl. Tailwind v4 gallery `@source` scanning
      and Google Fonts fetch at build time)

---

## Phase 3 — Deploy (Day 6, buffers to Day 7)

Owner account checklist — do in this exact order, `DEPLOY.md` has the click-paths:

1. [ ] **Neon** — create Postgres project, copy credentials
2. [ ] **Cloudflare R2** — bucket `slayo`, API token (object read/write),
       optional custom domain `images.slayo.space`
3. [ ] **Render** — New → Blueprint (reads `render.yaml`); paste:
       `SPRING_DATASOURCE_URL` as **JDBC** URL
       (`jdbc:postgresql://…?sslmode=require`), username/password, `OTP_FROM`,
       `SMTP_*`, `R2_*`, `GDRIVE_API_KEY`, `GOOGLE_CLIENT_ID/SECRET`,
       `GOOGLE_REDIRECT_URI=https://<svc>.onrender.com/auth/google/callback`,
       `TOKEN_ENCRYPTION_KEY` (long random, store it), `FRONTEND_URL`
4. [ ] **Netlify** — import repo; set env `AUTH_SERVICE_URL=https://<svc>.onrender.com`
       (**no trailing slash**, set for build *and* runtime — rewrites bake it in
       at build via `next.config.mjs`, server components fetch it at runtime)
5. [ ] **Domain** — attach `slayo.space` in Netlify, point DNS per Netlify,
       then set `FRONTEND_URL=https://slayo.space` on Render + redeploy
6. [ ] **Google Cloud** — OAuth client redirect URI exactly matches
       `GOOGLE_REDIRECT_URI` (no trailing slash); Drive API enabled; API key created.
       *Do not block launch on OAuth verification* — email/password + public-Drive
       API key works day one; private-folder connect follows verification.
7. [ ] **SMTP** — provider configured; SPF/DKIM if sending from `slayo.space`

### Post-deploy verification (all must pass)

- [ ] `curl https://<svc>.onrender.com/health` → deep health green (DB + R2)
- [ ] Register with a **real inbox** → OTP email actually arrives (not just logged)
- [ ] Create R2 gallery, upload ~20 photos → thumbnails load fast, from R2
      (confirm in browser network tab: images NOT hitting the Java service)
- [ ] Password gallery: wrong code rejected, right code unlocks, images not
      enumerable without unlock (no direct Google/R2 URLs leaked in API responses)
- [ ] Create event from a real Drive folder (200+ photos) → sync completes,
      progress visible, no OOM/timeout; publish → guest opens `/g/<slug>` on a phone
- [ ] Unpublished event URL → 404; expired event → gone; wrong event password → denied
- [ ] Login → studio → galleries/events flows through Netlify domain end-to-end
- [ ] No 50s cold starts (paid plan): first hit after idle is fast

---

## Week-2 fast follows (not launch blockers)

- [ ] Flyway migrations; remove `ddl-auto=update` (schema drift risk on Neon)
- [ ] Photo table replacing the `photosJson` TEXT blob (proper pagination/indexing)
- [ ] Redis (already stubbed in compose, unused in code) for rate limits, OAuth
      state nonces, Drive token cache — removes all single-instance in-memory state
- [ ] Parallelize event sync (bounded 3–4 files/event) if 200-photo test is slow
- [ ] ZIP download-all (streamed), signed download links, view analytics
- [ ] JWT refresh + revocation; move Google `#token=` fragment to httpOnly cookie exchange
- [ ] R2 orphan sweeper (failed deletes currently swallowed → orphaned objects)
- [ ] Metrics/alerts: sync duration, failure rate, Drive 429s
- [ ] Decide gateway's fate: delete it, or keep local-only (do not deploy a second
      service on free tier)

## Explicitly out of scope for this launch

Face-match guest delivery, WhatsApp delivery, Beam camera ingest, ReelIt,
culling/editing, TV selection film, selling/manager, paid billing/checkout.
These stay marketing "coming soon" until the core delivery loop is proven in prod.

---

## Definition of done

Deep `/health` green · real OTP email arrives · 500-photo event syncs without OOM ·
guest thumbnails load from R2/CDN, not Java · unpublished event 404s · wrong gallery
password cannot enumerate images · expired links die · zero cold-start waits ·
`./mvnw test` + `npm run build` both green · deployed at `slayo.space` via Netlify → Render (paid) → Neon + R2.
