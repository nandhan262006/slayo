import { cache } from "react";

import type { EventPhotosPage, EventPublic } from "../../lib/event-types";

const AUTH_SERVICE_URL =
  process.env.AUTH_SERVICE_URL?.replace(/\/$/, "") || "http://localhost:8001";

async function fetchJson<T>(path: string): Promise<T | null> {
  try {
    const res = await fetch(`${AUTH_SERVICE_URL}${path}`, { cache: "no-store" });
    if (!res.ok) return null;
    return (await res.json()) as T;
  } catch {
    return null;
  }
}

export const fetchEvent = cache(
  (slug: string): Promise<EventPublic | null> =>
    fetchJson<EventPublic>(`/events/public/${encodeURIComponent(slug)}`)
);

export async function fetchEventPhotos(
  slug: string,
  page = 1,
  pageSize = 24
): Promise<EventPhotosPage | null> {
  return fetchJson<EventPhotosPage>(
    `/events/public/${encodeURIComponent(slug)}/photos?page=${page}&pageSize=${pageSize}`
  );
}
