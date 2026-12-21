package com.slayo.auth.gallery.service;

import com.slayo.auth.gallery.dto.GalleryCreateRequest;
import com.slayo.auth.gallery.dto.PhotoResponse;
import com.slayo.auth.gallery.model.Gallery;
import com.slayo.auth.gallery.repository.GalleryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GalleryServiceTest {

    private GalleryRepository galleries;
    private GDriveService gdrive;
    private R2StorageService r2;
    private ObjectMapper mapper;
    private GalleryService service;

    @BeforeEach
    void setUp() {
        galleries = mock(GalleryRepository.class);
        gdrive = mock(GDriveService.class);
        r2 = mock(R2StorageService.class);
        mapper = mock(ObjectMapper.class);
        when(galleries.save(any(Gallery.class))).thenAnswer(invocation -> invocation.getArgument(0));
        service = new GalleryService(galleries, gdrive, r2, mapper);
    }

    private GalleryCreateRequest createRequest(String storage, String driveUrl) {
        return new GalleryCreateRequest("June Family", "", driveUrl, "", "studio", storage);
    }

    @Test
    void createsR2GalleryWithoutDriveFolder() {
        when(r2.configured()).thenReturn(true);
        when(galleries.existsBySlug(anyString())).thenReturn(false);

        var response = service.create(createRequest("r2", ""), 1L);

        assertEquals("r2", response.storage());
        assertEquals("june-family", response.slug());
        assertEquals(0, response.photoCount());
        verify(galleries).save(any(Gallery.class));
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
        when(galleries.findBySlug("june-family")).thenReturn(Optional.of(gallery));
        when(mapper.writeValueAsString(any())).thenReturn("[]");
        when(r2.putPhoto(anyString(), anyString(), any(byte[].class), anyString()))
                .thenReturn("aaaa-b.png");
        when(r2.listPhotos("june-family")).thenReturn(List.of(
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
    void issuesDirectUploadTicketsForR2Galleries() {
        Gallery gallery = new Gallery();
        gallery.setSlug("june-family");
        gallery.setStorage("r2");
        // Real presigner with dummy creds — signing is offline computation.
        GalleryService presigning = new GalleryService(
                galleries, gdrive,
                new R2StorageService("https://acc.r2.cloudflarestorage.com", "slayo", "k", "s"),
                mapper);

        var ticket = presigning.createUploadTicket(gallery, "beach shot.png", 1024L);

        assertTrue(ticket.id().endsWith("-beach-shot.png"));
        assertTrue(ticket.uploadUrl().contains("X-Amz-Signature="));
        assertTrue(ticket.uploadUrl().contains("/slayo/galleries/june-family/"));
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
    void confirmPhotosRelistsR2AndStoresFallback() throws Exception {
        Gallery gallery = new Gallery();
        gallery.setSlug("june-family");
        gallery.setStorage("r2");
        when(galleries.findBySlug("june-family")).thenReturn(Optional.of(gallery));
        when(mapper.writeValueAsString(any())).thenReturn("[]");
        when(r2.listPhotos("june-family")).thenReturn(List.of(
                new PhotoResponse("x.png", "x.png", "image/png", "t", "v", "d", 5L)));

        List<PhotoResponse> photos = service.confirmPhotos(gallery);

        assertEquals(1, photos.size());
        assertEquals("[]", gallery.getPhotosJson());
    }

    @Test
    void rejectsUploadsForDriveGalleries() {
        Gallery gallery = new Gallery();
        gallery.setSlug("june-family");
        gallery.setStorage("drive");
        when(galleries.findBySlug("june-family")).thenReturn(Optional.of(gallery));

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
}
