import type { Metadata } from "next";

import {
  GalleryRoute,
  galleryMetadata,
} from "../../_components/gallery-route";

export const dynamic = "force-dynamic";

type Props = { params: Promise<{ slug: string }> };

export async function generateMetadata({ params }: Props): Promise<Metadata> {
  const { slug } = await params;
  return galleryMetadata(slug);
}

export default async function ClientGalleryPage({ params }: Props) {
  const { slug } = await params;
  return <GalleryRoute slug={slug} variant="client" />;
}
