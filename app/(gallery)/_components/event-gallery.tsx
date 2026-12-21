"use client";

import { useCallback, useEffect, useRef, useState, type CSSProperties } from "react";
import Link from "next/link";

import {
  getTemplate,
  templateStyle,
} from "../../lib/gallery-templates";
import type {
  EventPhoto,
  EventPhotosPage,
  EventPublic,
} from "../../lib/event-types";

const PAGE_SIZE = 24;
const POLL_MS = 12_000;

const fmtDate = (iso: string) =>
  new Date(iso).toLocaleDateString("en-US", {
    year: "numeric",
    month: "long",
    day: "numeric",
  });

const fmtUpdated = (iso: string | null) => {
  if (!iso) return "";
  const date = new Date(iso);
  const diff = Date.now() - date.getTime();
  if (diff < 60_000) return "just now";
  if (diff < 3_600_000) return `${Math.floor(diff / 60_000)}m ago`;
  if (diff < 86_400_000) return `${Math.floor(diff / 3_600_000)}h ago`;
  return date.toLocaleDateString("en-US", { month: "short", day: "numeric" });
};

const pad = (n: number) => String(n).padStart(2, "0");

type Props = {
  slug: string;
  initialName: string;
  createdAt: string;
  initialLastSyncedAt: string | null;
  initialTotal: number;
  initialPhotos: EventPhoto[];
  initialHasMore: boolean;
};

export function EventGallery({
  slug,
  initialName,
  createdAt,
  initialLastSyncedAt,
  initialTotal,
  initialPhotos,
  initialHasMore,
}: Props) {
  const [name, setName] = useState(initialName);
  const [photos, setPhotos] = useState<EventPhoto[]>(initialPhotos);
  const [total, setTotal] = useState(initialTotal);
  const [lastSyncedAt, setLastSyncedAt] = useState<string | null>(initialLastSyncedAt);
  const [hasMore, setHasMore] = useState(initialHasMore);
  const [loadedPages, setLoadedPages] = useState(1);
  const [loadingMore, setLoadingMore] = useState(false);
  const [lb, setLb] = useState<number | null>(null);
  const [mounted, setMounted] = useState(false);
  const [newNotice, setNewNotice] = useState(0);
  const [touchStart, setTouchStart] = useState<number | null>(null);

  const template = getTemplate("studio");
  const sentinelRef = useRef<HTMLDivElement | null>(null);
  const loadingRef = useRef(false);
  const lastSyncedRef = useRef(initialLastSyncedAt);
  const totalRef = useRef(initialTotal);
  const loadedPagesRef = useRef(1);
  const countRef = useRef(initialPhotos.length);

  lastSyncedRef.current = lastSyncedAt;
  totalRef.current = total;
  loadedPagesRef.current = loadedPages;
  countRef.current = photos.length;

  useEffect(() => {
    setMounted(true);
  }, []);

  const endpoint = `/api/events/public/${encodeURIComponent(slug)}`;

  const loadMore = useCallback(async () => {
    if (loadingRef.current || !hasMore) return;
    loadingRef.current = true;
    setLoadingMore(true);
    try {
      const nextPage = loadedPagesRef.current + 1;
      const res = await fetch(`${endpoint}/photos?page=${nextPage}&pageSize=${PAGE_SIZE}`, {
        cache: "no-store",
      });
      if (!res.ok) return;
      const data = (await res.json()) as EventPhotosPage;
      setPhotos((prev) => {
        const seen = new Set(prev.map((p) => p.id));
        return [...prev, ...data.photos.filter((p) => !seen.has(p.id))];
      });
      setTotal(data.total);
      setHasMore(data.hasMore);
      setLoadedPages(nextPage);
      if (data.lastSyncedAt) setLastSyncedAt(data.lastSyncedAt);
    } catch {
      // Keep the current photos; the next scroll or poll can try again.
    } finally {
      loadingRef.current = false;
      setLoadingMore(false);
    }
  }, [endpoint, hasMore]);

  // Infinite scroll: load the next page when the sentinel gets close.
  useEffect(() => {
    const node = sentinelRef.current;
    if (!node || !hasMore) return;
    const observer = new IntersectionObserver(
      (entries) => {
        if (entries[0]?.isIntersecting) void loadMore();
      },
      { rootMargin: "700px 0px" }
    );
    observer.observe(node);
    return () => observer.disconnect();
  }, [hasMore, loadMore]);

  // Live updates: poll SLAYO's backend, never Google Drive.
  const refreshFromServer = useCallback(async () => {
    try {
      const metaRes = await fetch(endpoint, { cache: "no-store" });
      if (!metaRes.ok) return;
      const meta = (await metaRes.json()) as EventPublic;
      const changed =
        meta.lastSyncedAt !== lastSyncedRef.current ||
        meta.photoCount !== totalRef.current;
      if (!changed) return;

      const pages = Math.max(1, loadedPagesRef.current);
      const fresh: EventPhoto[] = [];
      let latestTotal = meta.photoCount;
      let latestHasMore = false;
      for (let page = 1; page <= pages; page++) {
        const res = await fetch(`${endpoint}/photos?page=${page}&pageSize=${PAGE_SIZE}`, {
          cache: "no-store",
        });
        if (!res.ok) return;
        const data = (await res.json()) as EventPhotosPage;
        fresh.push(...data.photos);
        latestTotal = data.total;
        latestHasMore = data.hasMore;
        if (!data.hasMore) break;
      }
      const seen = new Set<number>();
      const deduped = fresh.filter((p) => {
        if (seen.has(p.id)) return false;
        seen.add(p.id);
        return true;
      });
      const before = countRef.current;
      setPhotos(deduped);
      setTotal(latestTotal);
      setHasMore(latestHasMore);
      setLastSyncedAt(meta.lastSyncedAt);
      setName(meta.name);
      if (before > 0 && deduped.length > before) {
        setNewNotice(deduped.length - before);
      }
    } catch {
      // Ignore transient network errors; the next poll retries.
    }
  }, [endpoint]);

  useEffect(() => {
    const timer = window.setInterval(() => {
      if (document.visibilityState === "visible") void refreshFromServer();
    }, POLL_MS);
    return () => window.clearInterval(timer);
  }, [refreshFromServer]);

  const next = useCallback(
    () =>
      setLb((i) =>
        i === null ? null : (i + 1) % Math.max(1, countRef.current)
      ),
    []
  );
  const prev = useCallback(
    () =>
      setLb((i) =>
        i === null
          ? null
          : (i - 1 + Math.max(1, countRef.current)) % Math.max(1, countRef.current)
      ),
    []
  );

  useEffect(() => {
    if (lb !== null && lb >= photos.length) {
      setLb(photos.length > 0 ? photos.length - 1 : null);
    }
  }, [lb, photos.length]);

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

  return (
    <div
      className="t-bg flex min-h-screen flex-col"
      style={
        {
          ...templateStyle(template.vars),
          "--radius": template.radius,
        } as CSSProperties
      }
    >
      <header className="mx-auto flex w-full max-w-6xl items-center justify-between px-fluid py-fluid-sm">
        <span className="t-soft label">Live event gallery</span>
        <Link href="/" className="t-soft label transition-colors">
          SLAYO
        </Link>
      </header>

      <main className="t-bg mx-auto w-full max-w-6xl flex-1 px-fluid pb-fluid-md">
        <section className="border-b t-hairline pb-fluid-sm pt-fluid-sm">
          <p className="t-soft label mb-3 sm:mb-4">
            {fmtDate(createdAt)} · {total} {total === 1 ? "photo" : "photos"}
          </p>
          <h1 className="t-serif t-ink fluid-title tracking-tight break-words">
            {name}
          </h1>
          <div className="mt-4 flex flex-wrap items-center gap-x-3 gap-y-1 sm:mt-5">
            <span className="flex items-center gap-2">
              <span className="t-accent-bg inline-block h-2 w-2 rounded-full" />
              <span className="t-soft label">Updates automatically</span>
            </span>
            {mounted && lastSyncedAt && (
              <span className="t-soft label opacity-70">
                · Updated {fmtUpdated(lastSyncedAt)}
              </span>
            )}
          </div>
        </section>

        {photos.length === 0 ? (
          <div className="t-soft py-fluid-md text-center fluid-body">
            Photos are on their way. This gallery will show them as soon as the
            import finishes — no reload needed.
          </div>
        ) : (
          <section className="mt-6 columns-2 gap-3 sm:mt-10 sm:columns-3 lg:columns-4">
            {photos.map((photo, i) => (
              <button
                key={photo.id}
                type="button"
                onClick={() => setLb(i)}
                className="group t-surface relative mb-3 block w-full break-inside-avoid overflow-hidden text-left"
              >
                <img
                  src={photo.thumb}
                  alt={photo.name}
                  loading="lazy"
                  decoding="async"
                  draggable={false}
                  className="t-radius h-auto w-full object-cover transition-transform duration-700 ease-out group-hover:scale-[1.03]"
                />
                <span className="absolute inset-x-0 bottom-0 flex items-end justify-between bg-gradient-to-t from-black/55 to-transparent p-2.5 opacity-0 transition-opacity duration-300 group-hover:opacity-100">
                  <span className="truncate text-[10px] text-white/90 sm:text-[11px]">
                    {photo.name}
                  </span>
                  <span className="label shrink-0 text-white/80">
                    {pad(i + 1)}
                  </span>
                </span>
              </button>
            ))}
          </section>
        )}

        {hasMore && (
          <div ref={sentinelRef} className="flex justify-center py-10">
            <button
              type="button"
              onClick={() => void loadMore()}
              disabled={loadingMore}
              className="t-ink t-hairline border px-6 py-3 fluid-small tracking-wide transition-opacity hover:opacity-70 disabled:opacity-40"
            >
              {loadingMore ? "Loading more…" : "Load more photos"}
            </button>
          </div>
        )}
        {!hasMore && photos.length > 0 && (
          <p className="t-soft label mt-10 text-center">End of gallery</p>
        )}
      </main>

      <footer className="mx-auto flex w-full max-w-6xl items-center justify-between px-fluid py-fluid-sm safe-bottom">
        <span className="t-soft fluid-small">
          © {new Date().getFullYear()} SLAYO
        </span>
        <span className="t-soft label">Live gallery</span>
      </footer>

      {newNotice > 0 && (
        <button
          type="button"
          onClick={() => {
            setNewNotice(0);
            window.scrollTo({ top: document.body.scrollHeight, behavior: "smooth" });
          }}
          className="t-lbox-bg fixed bottom-5 left-1/2 z-40 -translate-x-1/2 rounded-full px-5 py-3 text-sm font-semibold shadow-2xl"
        >
          {newNotice} new {newNotice === 1 ? "photo" : "photos"} added · View
        </button>
      )}

      {lb !== null && photos[lb] && (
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
              type="button"
              onClick={() => setLb(null)}
              className="t-lbox-soft text-2xl leading-none transition-colors hover:text-[var(--lbox-ink)]"
              aria-label="Close"
            >
              ×
            </button>
          </div>

          <div className="relative flex flex-1 items-center justify-center px-2 pb-16 sm:px-4 sm:pb-20 md:px-20">
            <button
              type="button"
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
              onClick={(e) => e.stopPropagation()}
            >
              <img
                src={photos[lb].view}
                alt={photos[lb].name}
                draggable={false}
                className="mx-auto max-h-[75vh] w-auto max-w-full object-contain select-none sm:max-h-[82vh]"
              />
              <figcaption className="absolute -bottom-10 left-0 right-0 flex items-center justify-between gap-2 px-2 sm:-bottom-12 sm:gap-4 sm:px-0">
                <span className="t-lbox-soft truncate fluid-small">
                  {photos[lb].name}
                </span>
                <a
                  href={photos[lb].download}
                  download={photos[lb].name}
                  onClick={(e) => e.stopPropagation()}
                  className="t-lbox-hairline label t-lbox-soft shrink-0 border px-3 py-1.5 transition-colors hover:text-[var(--lbox-ink)] sm:px-4 sm:py-2"
                >
                  Download
                </a>
              </figcaption>
            </figure>

            <button
              type="button"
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
