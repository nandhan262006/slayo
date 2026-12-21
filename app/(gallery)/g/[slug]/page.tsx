import type { Metadata } from "next";
import { notFound } from "next/navigation";

import { EventGallery } from "../../_components/event-gallery";
import { fetchEvent, fetchEventPhotos } from "../../_components/fetch-event";

export const dynamic = "force-dynamic";

const PAGE_SIZE = 24;

type Props = { params: Promise<{ slug: string }> };

export async function generateMetadata({ params }: Props): Promise<Metadata> {
  const { slug } = await params;
  const event = await fetchEvent(slug);
  if (!event) {
    return {
      title: "Gallery · SLAYO",
      robots: { index: false, follow: false },
    };
  }
  return {
    title: `${event.name} · SLAYO`,
    description: `Photos from ${event.name} — a live gallery by SLAYO.`,
    robots: { index: false, follow: false },
  };
}

export default async function EventGalleryPage({ params }: Props) {
  const { slug } = await params;
  const event = await fetchEvent(slug);
  if (!event) notFound();

  const first = await fetchEventPhotos(slug, 1, PAGE_SIZE);

  return (
    <EventGallery
      slug={event.slug}
      initialName={event.name}
      createdAt={event.createdAt}
      initialLastSyncedAt={event.lastSyncedAt}
      initialTotal={event.photoCount}
      initialPhotos={first?.photos ?? []}
      initialHasMore={first?.hasMore ?? false}
    />
  );
}
