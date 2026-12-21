package com.slayo.auth.gallery.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class R2StorageServiceTest {

    @Test
    void buildsObjectKeysUnderTheGalleryPrefix() {
        assertEquals("galleries/weddings/abc.png", R2StorageService.key("weddings", "abc.png"));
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
    void presignsDirectPutUrlsForTheBrowser() {
        R2StorageService live = new R2StorageService(
                "https://acc123.r2.cloudflarestorage.com", "slayo", "key", "secret");

        R2StorageService.UploadTicket ticket = live.presignUpload("weddings", "beach shot.png");

        String url = ticket.url();
        assertTrue(url.startsWith("https://acc123.r2.cloudflarestorage.com/slayo/galleries/weddings/"));
        assertTrue(url.contains("X-Amz-Algorithm=AWS4-HMAC-SHA256"));
        assertTrue(url.contains("X-Amz-Expires=900"));
        assertTrue(url.contains("X-Amz-Signature="));
        assertTrue(url.contains("-beach-shot.png"));
        assertTrue(ticket.expiresAt().isAfter(java.time.Instant.now()));
    }
}
