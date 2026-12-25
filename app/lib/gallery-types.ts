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
