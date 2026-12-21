import type { TemplateId } from "./gallery-templates";

export type Photo = {
  id: string;
  name: string;
  mimeType: string;
  thumb: string;
  view: string;
  download: string;
  size?: number;
};

export type GallerySummary = {
  slug: string;
  title: string;
  client: string;
  driveUrl: string;
  password?: string;
  template: TemplateId;
  storage?: "drive" | "r2";
  published: boolean;
  createdAt: string;
  photoCount: number;
  shareUrl: string;
  clientShareUrl: string;
};

export type GalleryPublic = {
  slug: string;
  title: string;
  client: string;
  createdAt: string;
  template: TemplateId;
  hasPassword: boolean;
  photoCount: number;
};

/** Build a proxied image URL that routes through our server, never exposing Drive. */
export function proxiedImage(
  slug: string,
  photo: Photo,
  size: "thumb" | "full" = "full",
  code?: string
): string {
  let base = `/api/gallery/${encodeURIComponent(slug)}/image/${encodeURIComponent(
    photo.id
  )}?size=${size}`;
  if (code) base += `&code=${encodeURIComponent(code)}`;
  return base;
}

export function proxiedDownload(
  slug: string,
  photo: Photo,
  code?: string
): string {
  const base = `/api/gallery/${encodeURIComponent(
    slug
  )}/image/${encodeURIComponent(photo.id)}?dl=1`;
  if (code) return `${base}&code=${encodeURIComponent(code)}`;
  return base;
}
