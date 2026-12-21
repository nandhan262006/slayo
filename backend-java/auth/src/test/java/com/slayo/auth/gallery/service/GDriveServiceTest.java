package com.slayo.auth.gallery.service;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class GDriveServiceTest {

    private static final String FOLDER_ID = "1zBZ9tIbgIe1IMODqnrooQDE1P-Ipr0y1";
    private static final String IMAGE_ID = "17gqlINuRrUezOAHRC3IwlzTf-ZhLFWa5";
    private static final String PDF_ID = "1RkjpHc1yFPzOvpPLK7C5Vzw-IU5Mefek";

    private static final String HTML = """
            <div class="flip-entries">
              <div class="flip-entry" id="entry-1FPH9ooSdYbaBCveN_Z5nfQwbZLgp7VWE" tabindex="0" role="link">
                <div class="flip-entry-info"><a href="https://drive.google.com/drive/folders/1FPH9ooSdYbaBCveN_Z5nfQwbZLgp7VWE" target="_blank">
                  <div class="flip-entry-title">haldi</div>
                </a></div>
              </div>
              <div class="flip-entry" id="entry-%s" tabindex="0" role="link">
                <div class="flip-entry-info"><a href="https://drive.google.com/file/d/%s/view?usp=drive_web" target="_blank">
                  <img src="https://drive-thirdparty.googleusercontent.com/16/type/image/jpeg" alt=""/>
                  <div class="flip-entry-title">Wedding &amp; portrait.JPG</div>
                </a></div>
              </div>
              <div class="flip-entry" id="entry-%s" tabindex="0" role="link">
                <div class="flip-entry-info"><a href="https://drive.google.com/file/d/%s/view?usp=drive_web" target="_blank">
                  <img src="https://drive-thirdparty.googleusercontent.com/16/type/application/pdf" alt=""/>
                  <div class="flip-entry-title">notes.pdf</div>
                </a></div>
              </div>
            </div>
            """.formatted(IMAGE_ID, IMAGE_ID, PDF_ID, PDF_ID);

    @Test
    void parsesOnlyImagesFromPublicFolderMarkup() {
        var photos = GDriveService.parseEmbeddedEntries(HTML, null);

        assertEquals(1, photos.size());
        assertEquals(IMAGE_ID, photos.get(0).id());
        assertEquals("Wedding & portrait.JPG", photos.get(0).name());
        assertEquals("image/jpeg", photos.get(0).mimeType());
        assertTrue(photos.get(0).thumb().contains("drive.google.com/thumbnail"));
        assertTrue(photos.get(0).download().contains("export=download"));
    }

    @Test
    void addsResourceKeyToGeneratedImageUrls() {
        var photos = GDriveService.parseEmbeddedEntries(HTML, "abc123");

        assertEquals(1, photos.size());
        assertTrue(photos.get(0).thumb().endsWith("&resourcekey=abc123"));
        assertTrue(photos.get(0).download().endsWith("&resourcekey=abc123"));
    }

    @Test
    void parsesFolderLinkWithAndWithoutResourceKey() {
        var plain = GDriveService.parseFolderLink(
                "https://drive.google.com/drive/folders/" + FOLDER_ID + "?usp=drive_link");
        assertNotNullId(plain);
        assertNull(plain.resourceKey());

        var withKey = GDriveService.parseFolderLink(
                "https://drive.google.com/drive/folders/" + FOLDER_ID + "?resourcekey=xyz-1&usp=sharing");
        assertNotNullId(withKey);
        assertEquals("xyz-1", withKey.resourceKey());
    }

    @Test
    void driveWorksWithoutAnApiKey() {
        GDriveService service = new GDriveService(mock(ObjectMapper.class), "");

        assertTrue(service.configured());
    }

    private static void assertNotNullId(GDriveService.FolderLink link) {
        assertTrue(link != null && FOLDER_ID.equals(link.id()));
    }
}
