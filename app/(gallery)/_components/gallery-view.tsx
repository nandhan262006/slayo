"use client";

import { useCallback, useEffect, useState } from "react";

import type { Template } from "../../lib/gallery-templates";
import {
  proxiedDownload,
  proxiedImage,
  type Photo,
} from "../../lib/gallery-types";

const fmtDate = (iso: string) =>
  new Date(iso).toLocaleDateString("en-US", {
    year: "numeric",
    month: "long",
    day: "numeric",
  });

const pad = (n: number) => String(n).padStart(2, "0");

type Props = {
  slug: string;
  title: string;
  client: string;
  createdAt: string;
  photoCount: number;
  hasPassword: boolean;
  initialPhotos?: Photo[];
  template: Template;
};

export function GalleryView({
  slug,
  title,
  client,
  createdAt,
  photoCount,
  hasPassword,
  initialPhotos,
  template,
}: Props) {
  const [photos, setPhotos] = useState<Photo[] | undefined>(initialPhotos);
  const [code, setCode] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [lb, setLb] = useState<number | null>(null);

  const t = template;

  // If the page could not preload a public gallery, fetch it client-side.
  useEffect(() => {
    if (hasPassword || photos !== undefined) return;
    let cancelled = false;
    fetch(`/api/gallery/${encodeURIComponent(slug)}/photos`)
      .then((res) => (res.ok ? res.json() : null))
      .then((data) => {
        if (!cancelled && data && Array.isArray(data.photos)) {
          setPhotos(data.photos as Photo[]);
        }
      })
      .catch(() => undefined);
    return () => {
      cancelled = true;
    };
  }, [hasPassword, photos, slug]);

  const unlock = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setError("");
    try {
      const res = await fetch(
        `/api/gallery/${encodeURIComponent(slug)}/photos?code=${encodeURIComponent(
          code
        )}`
      );
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        setError(
          typeof data?.detail === "string"
            ? data.detail
            : data?.error || "That code didn't work."
        );
        return;
      }
      setPhotos(data.photos ?? []);
    } catch {
      setError("That code didn't work.");
    } finally {
      setBusy(false);
    }
  };

  const next = useCallback(
    () => setLb((i) => (i === null ? null : (i + 1) % (photos?.length ?? 1))),
    [photos]
  );
  const prev = useCallback(
    () =>
      setLb((i) =>
        i === null ? null : (i - 1 + (photos?.length ?? 1)) % (photos?.length ?? 1)
      ),
    [photos]
  );

  const [touchStart, setTouchStart] = useState<number | null>(null);

  const onTouchStart = useCallback((e: React.TouchEvent) => {
    setTouchStart(e.touches[0].clientX);
  }, []);

  const onTouchEnd = useCallback(
    (e: React.TouchEvent) => {
      if (touchStart === null) return;
      const diff = touchStart - e.changedTouches[0].clientX;
      if (Math.abs(diff) > 50) {
        if (diff > 0) next();
        else prev();
      }
      setTouchStart(null);
    },
    [touchStart, next, prev]
  );

  useEffect(() => {
    if (lb === null) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === "Escape") setLb(null);
      if (e.key === "ArrowRight") next();
      if (e.key === "ArrowLeft") prev();
    };
    window.addEventListener("keydown", onKey);
    document.body.style.overflow = "hidden";
    return () => {
      window.removeEventListener("keydown", onKey);
      document.body.style.overflow = "";
    };
  }, [lb, next, prev]);

  const centered = t.hero === "center";

  return (
    <div onContextMenu={(e) => e.preventDefault()}>
      <section
        className={`border-b t-hairline pb-fluid-sm pt-fluid-sm ${
          centered ? "text-center" : ""
        }`}
      >
        <p className="t-soft label mb-3 sm:mb-4">
          {client || title} · {fmtDate(createdAt)}
        </p>
        <h1 className="t-serif t-ink fluid-title tracking-tight">{title}</h1>
        <div
          className={`mt-4 flex ${
            centered ? "justify-center" : ""
          } gap-6 sm:mt-6 sm:gap-8`}
        >
          <span className="t-soft label">
            {photoCount} {photoCount === 1 ? "photo" : "photos"}
          </span>
        </div>
      </section>

      {photos === undefined ? (
        hasPassword ? (
          <section className="mx-auto max-w-sm py-fluid-md text-center">
            <p className="t-soft label mb-4 sm:mb-6">Private gallery</p>
            <h2 className="t-serif t-ink fluid-subtitle tracking-tight">
              Enter your access code
            </h2>
            <form onSubmit={unlock} className="mt-6 flex flex-col gap-3 sm:mt-8">
              <input
                value={code}
                onChange={(e) => setCode(e.target.value)}
                type="password"
                autoFocus
                placeholder="Access code"
                className="t-ink t-hairline mx-auto w-full max-w-[260px] border-b bg-transparent px-1 py-3 text-center text-lg outline-none transition-colors focus:border-[var(--ink)]"
              />
              {error && <p className="t-accent fluid-small">{error}</p>}
              <button
                type="submit"
                disabled={busy}
                className="t-accent-bg t-ink mx-auto mt-2 border border-[var(--ink)] px-6 py-3 fluid-small tracking-wide transition-opacity hover:opacity-80 disabled:opacity-50"
              >
                {busy ? "Opening…" : "Open gallery"}
              </button>
            </form>
          </section>
        ) : (
          <div className="t-soft py-fluid-md text-center">Loading…</div>
        )
      ) : null}

      {photos !== undefined && (
        <section
          className={`mt-6 grid grid-cols-2 gap-2 sm:mt-10 sm:gap-3 md:gap-4 gallery-images ${t.gridClass}`}
          style={{ gridAutoRows: t.featuredFirst ? "auto" : undefined }}
        >
          {photos.map((p, i) => {
            const featured = t.featuredFirst && i === 0;
            return (
              <button
                key={p.id}
                onClick={() => setLb(i)}
                className={`group t-surface relative overflow-hidden text-left ${
                  featured
                    ? "col-span-2 row-span-2 sm:col-span-2 sm:row-span-2"
                    : ""
                }`}
                style={{ aspectRatio: featured ? undefined : t.aspect }}
              >
                <div className="pointer-events-none absolute inset-0 z-10 flex items-center justify-center opacity-[0.07] select-none">
                  <span
                    className="rotate-[-25deg] whitespace-nowrap text-xl font-bold uppercase tracking-widest text-black sm:text-3xl md:text-5xl"
                    style={{ fontFamily: "var(--sans)" }}
                  >
                    {t.name || "Preview"}
                  </span>
                </div>
                <img
                  src={proxiedImage(slug, p, "thumb", code || undefined)}
                  alt={p.name}
                  loading="lazy"
                  draggable={false}
                  className="t-radius h-full w-full object-cover transition-transform duration-700 ease-out group-hover:scale-[1.04]"
                  style={featured ? { maxHeight: "none" } : undefined}
                />
                <span className="absolute inset-x-0 bottom-0 flex items-end justify-between bg-gradient-to-t from-black/50 to-transparent p-2 opacity-0 transition-opacity duration-300 group-hover:opacity-100 sm:p-3">
                  <span className="truncate text-[10px] text-white/90 sm:text-[11px]">
                    {p.name}
                  </span>
                  <span className="label shrink-0 text-white/80">
                    {pad(i + 1)}
                  </span>
                </span>
              </button>
            );
          })}
        </section>
      )}

      {lb !== null && photos && (
        <div
          className="t-lbox-bg lb-in fixed inset-0 z-50 flex flex-col safe-bottom"
          onClick={() => setLb(null)}
          onContextMenu={(e) => e.preventDefault()}
          onTouchStart={onTouchStart}
          onTouchEnd={onTouchEnd}
        >
          <div className="flex items-center justify-between px-4 py-3 sm:px-6 sm:py-5 safe-top">
            <span className="t-lbox-soft label">
              {pad(lb + 1)} / {pad(photos.length)}
            </span>
            <button
              onClick={() => setLb(null)}
              className="t-lbox-soft text-2xl leading-none transition-colors hover:text-[var(--lbox-ink)]"
              aria-label="Close"
            >
              ×
            </button>
          </div>

          <div className="relative flex flex-1 items-center justify-center px-2 pb-16 sm:px-4 sm:pb-20 md:px-20">
            <button
              onClick={(e) => {
                e.stopPropagation();
                prev();
              }}
              className="t-lbox-hairline t-lbox-soft absolute left-2 top-1/2 z-10 -translate-y-1/2 rounded-full border p-2 transition-colors hover:text-[var(--lbox-ink)] sm:left-4 md:left-8 sm:p-3"
              aria-label="Previous"
            >
              ←
            </button>

            <figure
              key={photos[lb].id}
              className="lb-rise relative max-h-[85vh] w-full sm:max-h-[82vh]"
            >
              <div className="pointer-events-none absolute inset-0 z-20 flex items-center justify-center opacity-[0.06] select-none">
                <span
                  className="rotate-[-20deg] whitespace-nowrap text-3xl font-bold uppercase tracking-widest text-black sm:text-5xl md:text-7xl"
                  style={{ fontFamily: "var(--sans)" }}
                >
                  {t.name || "Preview"}
                </span>
              </div>
              <img
                src={proxiedImage(slug, photos[lb], "full", code || undefined)}
                alt={photos[lb].name}
                draggable={false}
                className="mx-auto max-h-[75vh] w-auto max-w-full object-contain select-none sm:max-h-[82vh]"
              />
              <figcaption className="absolute -bottom-10 left-0 right-0 flex items-center justify-between gap-2 px-2 sm:-bottom-12 sm:gap-4 sm:px-0">
                <span className="t-lbox-soft truncate fluid-small">
                  {photos[lb].name}
                </span>
                <a
                  href={proxiedDownload(slug, photos[lb], code || undefined)}
                  download={photos[lb].name}
                  onClick={(e) => e.stopPropagation()}
                  className="t-lbox-hairline label t-lbox-soft shrink-0 border px-3 py-1.5 transition-colors hover:text-[var(--lbox-ink)] sm:px-4 sm:py-2"
                >
                  Download
                </a>
              </figcaption>
            </figure>

            <button
              onClick={(e) => {
                e.stopPropagation();
                next();
              }}
              className="t-lbox-hairline t-lbox-soft absolute right-2 top-1/2 z-10 -translate-y-1/2 rounded-full border p-2 transition-colors hover:text-[var(--lbox-ink)] sm:right-4 md:right-8 sm:p-3"
              aria-label="Next"
            >
              →
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
