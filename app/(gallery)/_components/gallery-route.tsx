import type { Metadata } from "next";
import { notFound } from "next/navigation";

import { getTemplate } from "../../lib/gallery-templates";
import type { Photo } from "../../lib/gallery-types";
import { fetchGallery, fetchPhotos } from "./fetch-gallery";
import { GalleryPageShell } from "./gallery-page";

export async function galleryMetadata(slug: string): Promise<Metadata> {
  const gallery = await fetchGallery(slug);
  if (!gallery) {
    return {
      title: "Gallery · SLAYO",
      robots: { index: false, follow: false },
    };
  }
  return {
    title: `${gallery.title} · SLAYO`,
    description: `${gallery.client || gallery.title} — a private gallery delivered with SLAYO.`,
    robots: { index: false, follow: false },
  };
}

export async function GalleryRoute({
  slug,
  variant,
}: {
  slug: string;
  variant: "site" | "client";
}) {
  const gallery = await fetchGallery(slug);
  if (!gallery) notFound();

  const template = getTemplate(gallery.template);
  // Always try to preload: for password galleries this only succeeds when
  // the visitor's access cookie is forwarded (see fetchPhotos); otherwise
  // it resolves undefined and the unlock form renders.
  const initialPhotos = (await fetchPhotos(slug)) ?? undefined;

  return (
    <GalleryPageShell
      slug={gallery.slug}
      title={gallery.title}
      client={gallery.client}
      createdAt={gallery.createdAt}
      photoCount={initialPhotos?.length ?? gallery.photoCount}
      hasPassword={gallery.hasPassword}
      initialPhotos={initialPhotos}
      template={template}
      variant={variant}
    />
  );
}
