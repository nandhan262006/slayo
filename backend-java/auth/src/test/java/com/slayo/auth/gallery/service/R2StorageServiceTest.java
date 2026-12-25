package com.slayo.auth.gallery.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class R2StorageServiceTest {

    @Test
    void buildsStudioScopedGalleryAndEventKeys() {
        assertEquals(
                "studios/7/galleries/weddings/originals/abc.png",
                R2Keys.galleryOriginal(7L, "weddings", "abc.png"));
        assertEquals(
                "studios/7/galleries/weddings/thumbs/abc.png",
                R2Keys.galleryThumb(7L, "weddings", "abc.png"));
        assertEquals(
                "studios/7/galleries/weddings/views/abc.png",
                R2Keys.galleryView(7L, "weddings", "abc.png"));
        assertEquals(
                "studios/7/events/reception/originals/driveFile_1",
                R2Keys.eventOriginal(7L, "reception", "driveFile_1"));
        assertEquals(
                "studios/7/events/reception/thumbs/driveFile_1",
                R2Keys.eventThumb(7L, "reception", "driveFile_1"));
        assertEquals(
                "studios/7/events/reception/views/driveFile_1",
                R2Keys.eventView(7L, "reception", "driveFile_1"));
        assertEquals("studios/7/_tmp/upload-1", R2Keys.tmpUpload(7L, "upload-1"));
    }

    @Test
    void keepsEveryKeyInsideItsStudioNamespace() {
        String prefix = R2Keys.studioPrefix(42L);
        assertTrue(R2Keys.galleryOriginal(42L, "g", "p.png").startsWith(prefix));
        assertTrue(R2Keys.eventOriginal(42L, "e", "f1").startsWith(prefix));
        assertTrue(R2Keys.tmpUpload(42L, "u1").startsWith(prefix));
        assertFalse(R2Keys.galleryOriginal(42L, "g", "p.png")
                .startsWith(R2Keys.studioPrefix(43L)));
    }

    @Test
    void rejectsTraversalAndInvalidSegments() {
        assertThrows(IllegalArgumentException.class, () -> R2Keys.studioPrefix(0L));
        assertThrows(IllegalArgumentException.class, () -> R2Keys.galleryPrefix(1L, "../etc"));
        assertThrows(IllegalArgumentException.class, () -> R2Keys.galleryOriginal(1L, "g", "a/b"));
        assertThrows(IllegalArgumentException.class, () -> R2Keys.galleryOriginal(1L, "g", ".."));
        assertThrows(IllegalArgumentException.class, () -> R2Keys.eventPrefix(1L, "bad slug"));
        assertThrows(IllegalArgumentException.class, () -> R2Keys.tmpUpload(1L, ""));
    }

    @Test
    void recoversDisplayNamesFromUploadIds() {
        assertEquals(
                "beach shot.png",
                R2StorageService.displayName("0198e5a2-7c1d-7b3e-9f2a-4c5d6e7f8a90-beach shot.png"));
        assertEquals("plain.png", R2StorageService.displayName("plain.png"));
    }

    @Test
    void sanitizesUnsafeFilenames() {
        assertEquals("my-shot.png", R2StorageService.sanitize("my shot.png"));
        assertEquals("a-b-c-.png", R2StorageService.sanitize("a/b\\c?.png"));
        String traversal = R2StorageService.sanitize("../../etc/passwd");
        assertFalse(traversal.contains("/"));
        assertFalse(traversal.contains(".."));
        assertEquals("photo", R2StorageService.sanitize("///"));
    }

    @Test
    void mapsImageExtensionsToMimeTypes() {
        assertEquals("image/jpeg", R2StorageService.mimeFor("IMG_0001.JPG"));
        assertEquals("image/png", R2StorageService.mimeFor("chart.png"));
        assertEquals("application/octet-stream", R2StorageService.mimeFor("notes.txt"));
    }

    @Test
    void recognisesImageSignatures() {
        assertTrue(R2StorageService.looksLikeImage(new byte[]{
                (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0, 0, 0, 0, 0, 0, 0, 0, 0}));
        assertTrue(R2StorageService.looksLikeImage(new byte[]{
                (byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 0, 0, 0, 0}));
        assertFalse(R2StorageService.looksLikeImage(
                "<html><script>".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        assertFalse(R2StorageService.looksLikeImage(new byte[]{1, 2, 3}));
    }

    @Test
    void presignsStudioScopedPutUrlsWithSignedContentType() {
        R2StorageService live = new R2StorageService(
                "https://acc123.r2.cloudflarestorage.com",
                "slayo", "key", "secret", "https://slayo.space");

        R2StorageService.UploadTicket ticket = live.presignUpload(
                7L, "weddings", "beach shot.png", "image/jpeg", 1234L);

        String url = ticket.url();
        assertTrue(url.startsWith(
                "https://acc123.r2.cloudflarestorage.com/slayo/studios/7/galleries/weddings/originals/"));
        assertTrue(url.contains("X-Amz-Algorithm=AWS4-HMAC-SHA256"));
        assertTrue(url.contains("X-Amz-Expires=900"));
        assertTrue(url.contains("X-Amz-Signature="));
        assertTrue(url.toLowerCase().contains("x-amz-signedheaders="));
        assertTrue(url.toLowerCase().contains("content-type"));
        assertTrue(url.toLowerCase().contains("content-length"));
        assertTrue(url.contains("-beach-shot.png"));
        assertEquals("image/jpeg", ticket.contentType());
        assertTrue(ticket.expiresAt().isAfter(java.time.Instant.now()));
    }

    @Test
    void presignsShortLivedGetAndDownloadUrls() {
        R2StorageService live = new R2StorageService(
                "https://acc123.r2.cloudflarestorage.com",
                "slayo", "key", "secret", "https://slayo.space");

        String thumb = live.presignGet(R2Keys.galleryThumb(7L, "weddings", "abc.png"));
        assertTrue(thumb.startsWith(
                "https://acc123.r2.cloudflarestorage.com/slayo/studios/7/galleries/weddings/thumbs/"));
        assertTrue(thumb.contains("X-Amz-Expires=900"));
        assertTrue(thumb.contains("X-Amz-Signature="));

        String download = live.presignDownload(
                R2Keys.galleryOriginal(7L, "weddings", "abc.png"), "beach shot.png");
        assertTrue(download.contains("response-content-disposition="));
        assertTrue(download.toLowerCase().contains("attachment"));
    }
}
