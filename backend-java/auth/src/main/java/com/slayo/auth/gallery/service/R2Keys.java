package com.slayo.auth.gallery.service;

import java.util.regex.Pattern;

/**
 * Single source of truth for every R2 object key. The bucket is laid out as a
 * per-studio tree so every photographer's data lives under its own prefix:
 *
 * <pre>
 * studios/{studioId}/galleries/{slug}/originals/{photoId}
 * studios/{studioId}/galleries/{slug}/thumbs/{photoId}
 * studios/{studioId}/galleries/{slug}/views/{photoId}
 * studios/{studioId}/events/{slug}/originals/{driveFileId}
 * studios/{studioId}/events/{slug}/thumbs/{driveFileId}
 * studios/{studioId}/events/{slug}/views/{driveFileId}
 * studios/{studioId}/_tmp/{uploadId}
 * </pre>
 */
public final class R2Keys {

    private static final Pattern SAFE_SEGMENT = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,254}");

    private R2Keys() {
    }

    public static String studioPrefix(long studioId) {
        if (studioId <= 0) {
            throw new IllegalArgumentException("studioId is required");
        }
        return "studios/" + studioId + "/";
    }

    public static String galleriesPrefix(long studioId) {
        return studioPrefix(studioId) + "galleries/";
    }

    public static String galleryPrefix(long studioId, String slug) {
        return galleriesPrefix(studioId) + segment(slug) + "/";
    }

    public static String galleryOriginalsPrefix(long studioId, String slug) {
        return galleryPrefix(studioId, slug) + "originals/";
    }

    public static String galleryOriginal(long studioId, String slug, String photoId) {
        return galleryOriginalsPrefix(studioId, slug) + segment(photoId);
    }

    public static String galleryThumb(long studioId, String slug, String photoId) {
        return galleryPrefix(studioId, slug) + "thumbs/" + segment(photoId);
    }

    public static String galleryView(long studioId, String slug, String photoId) {
        return galleryPrefix(studioId, slug) + "views/" + segment(photoId);
    }

    public static String eventsPrefix(long studioId) {
        return studioPrefix(studioId) + "events/";
    }

    public static String eventPrefix(long studioId, String slug) {
        return eventsPrefix(studioId) + segment(slug) + "/";
    }

    public static String eventOriginal(long studioId, String slug, String driveFileId) {
        return eventPrefix(studioId, slug) + "originals/" + eventSegment(driveFileId);
    }

    public static String eventThumb(long studioId, String slug, String driveFileId) {
        return eventPrefix(studioId, slug) + "thumbs/" + eventSegment(driveFileId);
    }

    public static String eventView(long studioId, String slug, String driveFileId) {
        return eventPrefix(studioId, slug) + "views/" + eventSegment(driveFileId);
    }

    /** Normalises a Google Drive file id into a safe single key segment. */
    static String eventSegment(String driveFileId) {
        String cleaned = (driveFileId == null ? "" : driveFileId.trim())
                .replaceAll("[^A-Za-z0-9._-]", "_")
                .replaceAll("\\.{2,}", ".")
                .replaceAll("^[._-]+", "");
        if (cleaned.isBlank()) {
            cleaned = "file";
        }
        if (cleaned.length() > 255) {
            cleaned = cleaned.substring(0, 255);
        }
        return cleaned;
    }

    public static String tmpUpload(long studioId, String uploadId) {
        return studioPrefix(studioId) + "_tmp/" + segment(uploadId);
    }

    static String segment(String value) {
        if (value == null) {
            throw new IllegalArgumentException("R2 key segment is required");
        }
        String trimmed = value.trim();
        if (!SAFE_SEGMENT.matcher(trimmed).matches() || trimmed.contains("..")) {
            throw new IllegalArgumentException("Invalid R2 key segment");
        }
        return trimmed;
    }
}
