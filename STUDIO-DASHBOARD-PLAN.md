# SLAYO Studio Dashboard — Implementation Plan

## Goal
Turn `/studio` into a real dashboard: a **left sidebar shell**, an **Overview** landing page, and an editable **Profile** page.

## Scope
First slice only — frontend + auth service. No new microservice, no DB migration.

## UX
```
┌ Topbar ─────────────────────────────────────────────┐
│ SIDEBAR             │  MAIN (changes per route)       │
│ • Overview          │  Overview: welcome + trial +    │
│ • Profile           │  stat cards + quick actions     │
│ • Events (soon)     │  Profile: editable form         │
│ • Galleries (soon)  │                                 │
│ • Admin*            │                                 │
│ • Sign out          │                                 │
└─────────────────────┴─────────────────────────────────┘
```
- Active link highlighted via `usePathname`.
- Mobile: sidebar collapses to a horizontal scroll strip.
- `Admin` shown only when `is_superadmin` (moved off the old studio card).

## File changes

### Create `app/studio/layout.tsx` — client shell + guard
- Capture Google `#token=` → localStorage, clean URL (logic from current `studio/page.tsx:22-26`).
- Read token → `GET /api/auth/me`; states `loading | ready | rejected`; redirect `/login` if missing/rejected.
- Render `Topbar` + `StudioUserProvider` + Sidebar + `<main className="studio-main">{children}</main>` + `Footer`.

### Create `app/studio/studio-user.tsx`
- React context providing the current `Me` to child routes; `useStudioUser()` hook to avoid re-fetching.

### Rewrite `app/studio/page.tsx` — Overview
- Welcome header (`studio_name`), membership info.
- **Trial card**: `daysLeft = 30 − (today − created_at)`, clamped; "Trial ended" at ≤0.
- **Stat cards** (reuse `.stat`): Plan (Starter, static), Member since, User ID, Days in trial. No fake event/guest numbers — placeholders marked "Connect events service".
- Quick actions: **Edit profile** (`/studio/profile`), **Pricing**.

### Create `app/studio/profile/page.tsx`
- Editable **Studio name**; read-only Email, Member since, ID.
- Save → `PATCH /api/auth/me`; inline success/error.

### Backend — `backend/services/auth`
- `schemas.py`: add `UserUpdate { studio_name: str (max 120) }`.
- `routes.py`: add `PATCH /me` guarded by `get_current_user`; update `studio_name`; return `UserOut`.
- No DB migration — reuses existing `studio_name` column.

### CSS — `app/globals.css`
- `.studio-shell` (grid sidebar + main), `.studio-side`, `.studio-nav a` + `.on` active, `.studio-main`, responsive stack ~800px.

## Verification
- `npm run build` passes; `/studio` and `/studio/profile` render.
- Backend smoke test: `PATCH /auth/me` with token updates and persists; no token → 401.
- Manual: login → sidebar + overview; edit profile → reload persists; logged-out → `/login`; non-admin has no Admin link.

## Decisions baked in
- **Plan** = static "Starter" label for now (billing later) — no fake data.
- **Email** read-only (changes need uniqueness + verification; separate task).
- Admin page (`/admin`) untouched — linked from the sidebar.

## Open questions
1. OK to move Google-token handling into the studio **layout** (covers `/studio` + `/studio/profile`)?
2. Keep **Email read-only** for this slice?
