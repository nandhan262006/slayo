package com.slayo.auth.gallery.service;

import com.slayo.auth.gallery.dto.GalleryCreateRequest;
import com.slayo.auth.gallery.dto.GalleryResponse;
import com.slayo.auth.gallery.dto.PhotoResponse;
import com.slayo.auth.gallery.model.Gallery;
import com.slayo.auth.gallery.repository.GalleryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GalleryServiceTest {

    private GalleryRepository galleries;
    private GDriveService gdrive;
    private R2StorageService r2;
    private ObjectMapper mapper;
    private PasswordEncoder passwordEncoder;
    private GalleryService service;

    @BeforeEach
    void setUp() {
        galleries = mock(GalleryRepository.class);
        gdrive = mock(GDriveService.class);
        r2 = mock(R2StorageService.class);
        mapper = mock(ObjectMapper.class);
        passwordEncoder = new BCryptPasswordEncoder();
        when(galleries.save(any(Gallery.class))).thenAnswer(invocation -> invocation.getArgument(0));
        service = new GalleryService(galleries, gdrive, r2, mapper, passwordEncoder);
    }

    private GalleryCreateRequest createRequest(String storage, String driveUrl) {
        return createRequest(storage, driveUrl, "");
    }

    private GalleryCreateRequest createRequest(String storage, String driveUrl, String password) {
        return new GalleryCreateRequest("June Family", "", driveUrl, password, "studio", storage);
    }

    @Test
    void createsR2GalleryWithoutDriveFolder() {
        when(r2.configured()).thenReturn(true);
        when(galleries.existsBySlug(anyString())).thenReturn(false);

        GalleryResponse response = service.create(createRequest("r2", ""), 1L);

        assertEquals("r2", response.storage());
        assertEquals("june-family", response.slug());
        assertEquals(0, response.photoCount());
        verify(galleries).save(any(Gallery.class));
    }

    @Test
    void hashesGalleryPasswordsAndNeverReturnsThem() {
        when(r2.configured()).thenReturn(true);
        when(galleries.existsBySlug(anyString())).thenReturn(false);

        GalleryResponse response = service.create(createRequest("r2", "", "beach2026"), 1L);

        assertNull(response.password());
        org.mockito.ArgumentCaptor<Gallery> saved = org.mockito.ArgumentCaptor.forClass(Gallery.class);
        verify(galleries).save(saved.capture());
        String stored = saved.getValue().getPassword();
        assertNotEquals("beach2026", stored);
        assertTrue(stored.startsWith("$2"));
        assertTrue(service.isProtected(saved.getValue()));
        assertTrue(service.passwordMatches(saved.getValue(), "beach2026"));
        assertFalse(service.passwordMatches(saved.getValue(), "wrong"));
    }

    @Test
    void acceptsLegacyPlaintextPasswordsInConstantTime() {
        Gallery gallery = new Gallery();
        gallery.setPassword("old-code");

        assertTrue(service.passwordMatches(gallery, "old-code"));
        assertFalse(service.passwordMatches(gallery, "other-code"));
    }

    @Test
    void rejectsR2GalleryWhenNotConfigured() {
        when(r2.configured()).thenReturn(false);

        ResponseStatusException error = assertThrows(
                ResponseStatusException.class,
                () -> service.create(createRequest("r2", ""), 1L));

        assertEquals(400, error.getStatusCode().value());
    }

    @Test
    void rejectsDriveGalleryWithBadLink() {
        ResponseStatusException error = assertThrows(
                ResponseStatusException.class,
                () -> service.create(createRequest("drive", "not-a-drive-link"), 1L));

        assertEquals(400, error.getStatusCode().value());
    }

    @Test
    void uploadsPhotosIntoR2GalleryAndRefreshesListing() throws Exception {
        Gallery gallery = new Gallery();
        gallery.setSlug("june-family");
        gallery.setStorage("r2");
        gallery.setOwnerId(1L);
        when(galleries.findBySlug("june-family")).thenReturn(Optional.of(gallery));
        when(mapper.writeValueAsString(any())).thenReturn("[]");
        when(r2.putGalleryPhoto(eq(1L), eq("june-family"), eq("beach.png"), any(byte[].class), eq("image/png")))
                .thenReturn("aaaa-b.png");
        List<PhotoResponse> metadata = List.of(
                new PhotoResponse("aaaa-b.png", "b.png", "image/png", "", "", "", 10L));
        when(r2.listGalleryPhotoMetadata(1L, "june-family")).thenReturn(metadata);
        when(r2.signGalleryPhotos(eq(1L), eq("june-family"), anyList())).thenReturn(List.of(
                new PhotoResponse("aaaa-b.png", "b.png", "image/png", "t", "v", "d", 10L)));

        MockMultipartFile file = new MockMultipartFile(
                "files", "beach.png", "image/png", new byte[] {1, 2, 3});

        List<PhotoResponse> photos = service.uploadPhotos(gallery, List.of(file));

        assertEquals(1, photos.size());
        assertEquals("b.png", photos.get(0).name());
        assertEquals("[]", gallery.getPhotosJson());
        verify(galleries).save(gallery);
    }

    @Test
    void issuesStudioScopedDirectUploadTicketsForR2Galleries() {
        Gallery gallery = new Gallery();
        gallery.setSlug("june-family");
        gallery.setStorage("r2");
        gallery.setOwnerId(1L);
        // Real presigner with dummy creds — signing is offline computation.
        GalleryService presigning = new GalleryService(
                galleries, gdrive,
                new R2StorageService(
                        "https://acc.r2.cloudflarestorage.com", "slayo", "k", "s", "https://slayo.space"),
                mapper, passwordEncoder);

        var ticket = presigning.createUploadTicket(gallery, "beach shot.png", 1024L);

        assertTrue(ticket.id().endsWith("-beach-shot.png"));
        assertTrue(ticket.uploadUrl().contains("X-Amz-Signature="));
        assertTrue(ticket.uploadUrl().contains("/slayo/studios/1/galleries/june-family/originals/"));
        assertEquals("image/png", ticket.contentType());
    }

    @Test
    void rejectsTicketsForDriveGalleriesAndBlankFilenames() {
        Gallery drive = new Gallery();
        drive.setSlug("june-family");
        drive.setStorage("drive");
        when(galleries.findBySlug("june-family")).thenReturn(Optional.of(drive));
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> service.createUploadTicket(drive, "a.png", 1024L)).getStatusCode().value());
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> service.createUploadTicket(drive, "  ", 1024L)).getStatusCode().value());
    }

    @Test
    void confirmPhotosValidatesUploadsAndSignsFreshUrls() throws Exception {
        Gallery gallery = new Gallery();
        gallery.setSlug("june-family");
        gallery.setStorage("r2");
        gallery.setOwnerId(1L);
        when(galleries.findBySlug("june-family")).thenReturn(Optional.of(gallery));
        when(mapper.writeValueAsString(any())).thenReturn("[]");
        List<PhotoResponse> metadata = List.of(
                new PhotoResponse("x.png", "x.png", "image/png", "", "", "", 5L));
        when(r2.listGalleryPhotoMetadata(1L, "june-family")).thenReturn(metadata);
        when(r2.signGalleryPhotos(eq(1L), eq("june-family"), anyList())).thenReturn(List.of(
                new PhotoResponse("x.png", "x.png", "image/png", "t", "v", "d", 5L)));

        List<PhotoResponse> photos = service.confirmPhotos(gallery);

        assertEquals(1, photos.size());
        assertEquals("[]", gallery.getPhotosJson());
        verify(r2).confirmGalleryUploads(1L, "june-family", GalleryService.MAX_UPLOAD_BYTES);
    }

    @Test
    void rejectsUploadsForDriveGalleries() {
        Gallery gallery = new Gallery();
        gallery.setSlug("june-family");
        gallery.setStorage("drive");

        MockMultipartFile file = new MockMultipartFile(
                "files", "beach.png", "image/png", new byte[] {1});

        assertThrows(
                ResponseStatusException.class,
                () -> service.uploadPhotos(gallery, List.of(file)));
    }

    @Test
    void rejectsPhotoDeleteForDriveGalleries() {
        Gallery gallery = new Gallery();
        gallery.setSlug("june-family");
        gallery.setStorage("drive");
        when(galleries.findBySlug("june-family")).thenReturn(Optional.of(gallery));

        assertThrows(
                ResponseStatusException.class,
                () -> service.deletePhoto("june-family", "x.png", 1L));
    }

    @Test
    void publicPhotosForR2KeepTheGalleryOwnerScope() {
        Gallery gallery = new Gallery();
        gallery.setSlug("june-family");
        gallery.setStorage("r2");
        gallery.setOwnerId(1L);
        List<PhotoResponse> signed = List.of(
                new PhotoResponse("a.png", "a.png", "image/png", "t", "v", "d", 5L));
        when(r2.listGalleryPhotos(1L, "june-family")).thenReturn(signed);

        List<PhotoResponse> photos = service.photos(gallery);

        assertEquals(signed, photos);
        verify(r2).listGalleryPhotos(1L, "june-family");
    }

    @Test
    void driveGalleriesReturnProxiedUrlsInsteadOfDirectDriveLinks() {
        Gallery gallery = new Gallery();
        gallery.setSlug("june-family");
        gallery.setStorage("drive");
        gallery.setDriveUrl("https://drive.google.com/drive/folders/1zBZ9tIbgIe1IMODqnrooQDE1P-Ipr0y1");
        gallery.setFolderId("1zBZ9tIbgIe1IMODqnrooQDE1P-Ipr0y1");
        when(gdrive.listFolderFilesCached(anyString(), any())).thenReturn(List.of(
                new PhotoResponse("img1", "a.jpg", "image/jpeg",
                        "https://drive.google.com/thumbnail?id=img1",
                        "https://drive.google.com/thumbnail?id=img1&sz=w2200",
                        "https://drive.google.com/uc?export=download&id=img1",
                        100L)));

        List<PhotoResponse> photos = service.photos(gallery);

        assertEquals(1, photos.size());
        assertTrue(photos.get(0).thumb().startsWith("/api/gallery/june-family/image/img1?size=thumb"));
        assertTrue(photos.get(0).view().startsWith("/api/gallery/june-family/image/img1?size=full"));
        assertTrue(photos.get(0).download().contains("?dl=1"));
        assertFalse(photos.get(0).thumb().contains("drive.google.com"));
    }
}
