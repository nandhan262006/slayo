import { cache } from "react";
import { cookies } from "next/headers";

import type { GalleryPublic, Photo } from "../../lib/gallery-types";

const AUTH_SERVICE_URL =
  process.env.AUTH_SERVICE_URL?.replace(/\/$/, "") || "http://localhost:8001";

async function fetchJson<T>(
  path: string,
  headers?: Record<string, string>
): Promise<T | null> {
  try {
    const res = await fetch(`${AUTH_SERVICE_URL}${path}`, {
      cache: "no-store",
      headers,
    });
    if (!res.ok) return null;
    return (await res.json()) as T;
  } catch {
    return null;
  }
}

export const fetchGallery = cache(
  (slug: string): Promise<GalleryPublic | null> =>
    fetchJson<GalleryPublic>(`/gallery/${encodeURIComponent(slug)}`)
);

export async function fetchPhotos(slug: string): Promise<Photo[] | null> {
  // Forward the visitor's cookies so a returning visitor's gallery access
  // cookie (set on unlock) is honoured during server-side preload instead
  // of always re-prompting for the code. Without it the backend 403s and
  // this returns null, leaving the unlock form to render as before.
  let cookieHeader: string | undefined;
  try {
    const all = (await cookies()).getAll();
    if (all.length > 0) {
      cookieHeader = all.map((c) => `${c.name}=${c.value}`).join("; ");
    }
  } catch {
    // Not in a request scope (e.g. static generation) - fetch anonymously.
  }
  const data = await fetchJson<{ photos?: Photo[] }>(
    `/gallery/${encodeURIComponent(slug)}/photos`,
    cookieHeader ? { Cookie: cookieHeader } : undefined
  );
  return Array.isArray(data?.photos) ? data.photos : null;
}
