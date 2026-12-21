# SLAYO Frontend — Design Brief (you build this)

Design language: SAME as the landing page. Reuse `app/globals.css` classes
(`.card`, `.btn`, `.topbar`, `.section`, `.tag`...). Do NOT invent a second style.

## Design tokens (copy-paste ready)

| Token | Value | Use for |
|---|---|---|
| `--bg` | #F2F3F5 | page background |
| `--surface` | #FFFFFF | cards |
| `--ink` | #121316 | headings, dark blocks |
| `--muted` | #63696F | body text |
| `--line` | #DFE2E6 | borders |
| `--accent` | #1D4ED8 | one blue only — buttons, links, active states |
| `--moss` | #123322 | one dark-green block max per page |
| radius | 18px | cards / 999px pills |
| h2 | clamp(30px,3.6vw,44px), letter-spacing -.03em | section titles |
| section spacing | 56px 0 | every section |

Rules: one accent color, generous whitespace, no gradients except the two
existing `.visual-block` ones, system font stack, 1200px `.wrap` container.

## Next.js App Router — 60-second crash course

- `app/page.tsx` = the `/` route. You already have this.
- New page = new folder + `page.tsx`: `app/products/page.tsx` → `/products`
- Shared UI goes in `app/components/` → import as `import Topbar from "../components/Topbar"`
- Metadata per page: export `export const metadata = { title: "..." }`
- Links between pages: `import Link from "next/link"` → `<Link href="/products">`
  (NOT `<a>` for internal pages — Next preloads them)

## Site map — build in this order

### 1. Refactor first (do before new pages) — `/` stays as-is
- [ ] Extract `Topbar` (with `Links` wired to real pages) + `Footer` into
      `app/components/` and use them in the landing page. Every new page
      reuses them. This is your first components lesson.

### 2. `/products` — the catalog
One bento `.cast`-style grid, 6 cards (Gallery, Beam, ReelIt, Culling+Edit,
TV+Selection, Selling+Manager). Each card: name, one-line promise, 3 bullet
features, chapter badge (`Ch 01–05` style, reuse `.tag`). Dark feature card
for Gallery (like `.cast-main`). One CTA at bottom → `/pricing`.

### 3. `/pricing`
3 tiers in `.card`s: Starter ₹0 / Studio ₹1,499 / Studio Pro ₹3,999 (monthly,
"30 days free, no card" under the buttons). Middle card = highlighted
(2px `--accent` border + "Most popular" `.tag`). Feature list = ✓ rows.
Simple pricing FAQ (3 `details` items). NOT the renewal-pricing from the
story — this is subscription pricing.

### 4. `/faq`
Hero + category `.tag` filter row (Products / Guests / Billing / Tech) +
`details` accordions (move the 5 landing FAQ items here + add ~7 more).
Client component for filtering — your first `"use client"` page.

### 5. Footer component
4 columns: logo+tagline, Products links, Company, "Study project" disclaimer.
Reuse `.topbar`-style border-top.

## Definition of done (per page)
- Nav links work, no dead links
- Mobile: stacks to 1 column (copy the existing media queries)
- `npm run build` passes with zero errors
- H2s use the token scale, buttons use `.btn`/`.btn-primary`

## Debug protocol
Build page 2 (refactor) alone, `npm run build`, then page 3. Stuck 20 min?
Paste me: exact error + the file. I ask questions, you fix.
