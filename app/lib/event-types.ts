export type EventSyncStatus =
  | "pending"
  | "importing"
  | "syncing"
  | "ready"
  | "error";

export type StudioEvent = {
  id: number;
  name: string;
  slug: string;
  driveFolderId: string;
  driveFolderUrl: string;
  syncStatus: EventSyncStatus;
  lastSyncedAt: string | null;
  lastSyncError: string | null;
  createdAt: string;
  updatedAt: string;
  photoCount: number;
  syncProcessed: number;
  syncTotal: number;
  coverImageId: number | null;
  coverUrl: string | null;
  galleryPath: string;
};

export type EventPublic = {
  slug: string;
  name: string;
  createdAt: string;
  lastSyncedAt: string | null;
  photoCount: number;
};

export type EventPhoto = {
  id: number;
  name: string;
  mimeType: string;
  thumb: string;
  view: string;
  download: string;
  size?: number | null;
  modifiedTime?: string | null;
};

export type EventPhotosPage = {
  photos: EventPhoto[];
  page: number;
  pageSize: number;
  total: number;
  hasMore: boolean;
  lastSyncedAt: string | null;
};

export type EventsConfig = {
  drive: boolean;
  r2: boolean;
  driveConnected: boolean;
  oauthAvailable: boolean;
};
