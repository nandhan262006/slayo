package com.slayo.auth.gallery.service;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import com.slayo.auth.gallery.dto.GalleryCreateRequest;
import com.slayo.auth.gallery.dto.GalleryPublicResponse;
import com.slayo.auth.gallery.dto.GalleryResponse;
import com.slayo.auth.gallery.dto.GalleryUpdateRequest;
import com.slayo.auth.gallery.dto.PhotoResponse;
import com.slayo.auth.gallery.dto.PhotoUploadTicket;
import com.slayo.auth.gallery.model.Gallery;
import com.slayo.auth.gallery.repository.GalleryRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Service
public class GalleryService {

    private static final Set<String> TEMPLATES =
            Set.of("studio", "artprint", "technical", "noir", "aether");
    private static final String STORAGE_R2 = "r2";
    public static final long MAX_UPLOAD_BYTES = 25L * 1024 * 1024;
    private static final int MAX_FILENAME_LENGTH = 200;

    private final GalleryRepository galleries;
    private final GDriveService gdrive;
    private final R2StorageService r2;
    private final ObjectMapper mapper;
    private final PasswordEncoder passwordEncoder;

    public GalleryService(
            GalleryRepository galleries,
            GDriveService gdrive,
            R2StorageService r2,
            ObjectMapper mapper,
            PasswordEncoder passwordEncoder) {
        this.galleries = galleries;
        this.gdrive = gdrive;
        this.r2 = r2;
        this.mapper = mapper;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public List<GalleryResponse> list(Long ownerId) {
        return galleries.findAllByOwnerIdOrderByCreatedAtDesc(ownerId).stream()
                .map((g) -> response(g, toPhotos(g.getPhotosJson())))
                .toList();
    }

    @Transactional
    public GalleryResponse create(GalleryCreateRequest request, Long ownerId) {
        String storage = normalizeStorage(request.storage());
        String title = trim(request.title());
        String client = trim(request.client());
        if (title.isBlank() && client.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Give the gallery a name.");
        }

        Gallery gallery = new Gallery();
        gallery.setStorage(storage);
        gallery.setTitle(title.isBlank() ? client : title);
        gallery.setClient(client);
        String password = trim(request.password());
        gallery.setPassword(password.isEmpty() ? null : hashPassword(password));
        gallery.setTemplate(normalizeTemplate(request.template()));
        gallery.setPublished(true);
        gallery.setOwnerId(ownerId);
        gallery.setSlug(uniqueSlug(title.isBlank() ? client : title));

        List<PhotoResponse> photos = List.of();
        if (STORAGE_R2.equals(storage)) {
            if (!r2.configured()) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "R2 storage is not configured. Set R2_ENDPOINT, R2_BUCKET, R2_ACCESS_KEY_ID and R2_SECRET_ACCESS_KEY.");
            }
            gallery.setDriveUrl("");
            gallery.setFolderId(gallery.getSlug());
        } else {
            GDriveService.FolderLink link = GDriveService.parseFolderLink(request.driveUrl());
            if (link == null || link.id() == null) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Could not read a Google Drive folder link. Paste a folder share link or folder ID.");
            }

            photos = gdrive.listFolderFiles(link.id(), link.resourceKey());
            if (photos.isEmpty()) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "No photos found in that folder. Add image files and share the folder publicly.");
            }

            gallery.setDriveUrl(trim(request.driveUrl()));
            gallery.setFolderId(link.id());
            gallery.setPhotosJson(toJson(photos));
        }

        return response(galleries.save(gallery), photos);
    }

    @Transactional
    public GalleryResponse update(String slug, GalleryUpdateRequest request, Long ownerId) {
        Gallery gallery = requireOwned(slug, ownerId);

        if (request.title() != null) {
            String next = trim(request.title());
            if (!next.isEmpty()) {
                gallery.setTitle(next);
            }
        }
        if (request.client() != null) {
            gallery.setClient(trim(request.client()));
        }
        if (request.published() != null) {
            gallery.setPublished(request.published());
        }
        if (request.password() != null) {
            String next = trim(request.password());
            gallery.setPassword(next.isEmpty() ? null : hashPassword(next));
        }
        if (request.template() != null && TEMPLATES.contains(request.template())) {
            gallery.setTemplate(request.template());
        }

        if (!STORAGE_R2.equals(gallery.getStorage())) {
            try {
                GDriveService.FolderLink link = GDriveService.parseFolderLink(gallery.getDriveUrl());
                String resourceKey = link == null ? null : link.resourceKey();
                gdrive.invalidate(gallery.getFolderId(), resourceKey);
                List<PhotoResponse> photos = gdrive.listFolderFiles(gallery.getFolderId(), resourceKey);
                gallery.setPhotosJson(toJson(photos));
            } catch (RuntimeException ignored) {
                // Keep the last known listing if Drive is temporarily unreachable.
            }
        }

        return response(galleries.save(gallery), toPhotos(gallery.getPhotosJson()));
    }

    @Transactional
    public boolean delete(String slug, Long ownerId) {
        Gallery gallery = galleries.findBySlugAndOwnerId(slug, ownerId).orElse(null);
        if (gallery == null) {
            return false;
        }
        deleteStoredPhotos(gallery, ownerId);
        galleries.delete(gallery);
        return true;
    }

    /** Deletes every gallery owned by a user and its stored photos (used on account delete). */
    @Transactional
    public void deleteAllForOwner(Long ownerId) {
        for (Gallery gallery : galleries.findAllByOwnerIdOrderByCreatedAtDesc(ownerId)) {
            deleteStoredPhotos(gallery, ownerId);
            galleries.delete(gallery);
        }
    }

    private void deleteStoredPhotos(Gallery gallery, Long ownerId) {
        if (!STORAGE_R2.equals(gallery.getStorage())) {
            return;
        }
        try {
            r2.deleteGallery(ownerId, gallery.getSlug());
        } catch (RuntimeException ignored) {
            // The DB row still goes away; a failed R2 cleanup must not block it.
        }
    }

    /** Uploads image files into an R2 gallery's originals prefix and refreshes the listing. */
    public List<PhotoResponse> uploadPhotos(Gallery gallery, List<MultipartFile> files) {
        if (!STORAGE_R2.equals(gallery.getStorage())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Only R2-backed galleries accept uploads.");
        }
        long ownerId = requireOwner(gallery);
        if (files == null || files.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No files uploaded.");
        }

        List<PhotoResponse> uploaded = new ArrayList<>();
        for (MultipartFile file : files) {
            if (file == null || file.isEmpty()) {
                continue;
            }
            String filename = file.getOriginalFilename() == null ? "photo" : file.getOriginalFilename();
            String contentType = file.getContentType();
            if (contentType == null || !contentType.startsWith("image/")) {
                String derived = R2StorageService.mimeFor(filename);
                if (!derived.startsWith("image/")) {
                    throw new ResponseStatusException(
                            HttpStatus.BAD_REQUEST, "Only image files can be uploaded: " + filename);
                }
                contentType = derived;
            }

            byte[] bytes;
            try {
                bytes = file.getBytes();
            } catch (IOException error) {
                throw new ResponseStatusException(
                        HttpStatus.INTERNAL_SERVER_ERROR, "Could not read uploaded file " + filename);
            }

            String id = r2.putGalleryPhoto(ownerId, gallery.getSlug(), filename, bytes, contentType);
            uploaded.add(new PhotoResponse(
                    id,
                    R2StorageService.displayName(id),
                    contentType,
                    "",
                    "",
                    "",
                    (long) bytes.length));
        }
        if (uploaded.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No files uploaded.");
        }

        try {
            List<PhotoResponse> metadata = r2.listGalleryPhotoMetadata(ownerId, gallery.getSlug());
            gallery.setPhotosJson(toJson(metadata));
            galleries.save(gallery);
            return r2.signGalleryPhotos(ownerId, gallery.getSlug(), metadata);
        } catch (RuntimeException ignored) {
            galleries.save(gallery);
            return r2.signGalleryPhotos(ownerId, gallery.getSlug(), uploaded);
        }
    }

    /** Hands out a presigned PUT url so the browser uploads straight to R2. */
    public PhotoUploadTicket createUploadTicket(Gallery gallery, String filename, Long sizeBytes) {
        if (!STORAGE_R2.equals(gallery.getStorage())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Only R2-backed galleries accept uploads.");
        }
        String safe = filename == null ? "" : filename.trim();
        if (safe.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Filename is required.");
        }
        if (safe.length() > MAX_FILENAME_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Filename is too long.");
        }
        String contentType = R2StorageService.mimeFor(safe);
        if (!contentType.startsWith("image/")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only image files can be uploaded.");
        }
        if (sizeBytes == null || sizeBytes <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "File size is required.");
        }
        if (sizeBytes > MAX_UPLOAD_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "File is larger than 25 MB.");
        }
        long ownerId = requireOwner(gallery);
        R2StorageService.UploadTicket ticket = r2.presignUpload(
                ownerId, gallery.getSlug(), safe, contentType, sizeBytes);
        return new PhotoUploadTicket(
                ticket.id(), ticket.url(), ticket.contentType(), ticket.expiresAt());
    }

    /** Validates direct uploads, generates derivatives, and refreshes the cached listing. */
    public List<PhotoResponse> confirmPhotos(Gallery gallery) {
        if (!STORAGE_R2.equals(gallery.getStorage())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Only R2-backed galleries accept uploads.");
        }
        long ownerId = requireOwner(gallery);
        r2.confirmGalleryUploads(ownerId, gallery.getSlug(), MAX_UPLOAD_BYTES);
        List<PhotoResponse> metadata = r2.listGalleryPhotoMetadata(ownerId, gallery.getSlug());
        try {
            gallery.setPhotosJson(toJson(metadata));
            galleries.save(gallery);
        } catch (RuntimeException ignored) {
            // Listing refresh is best-effort.
        }
        return r2.signGalleryPhotos(ownerId, gallery.getSlug(), metadata);
    }

    /** Deletes one photo from an R2 gallery and refreshes the cached listing. */
    @Transactional
    public void deletePhoto(String slug, String photoId, Long ownerId) {
        Gallery gallery = requireOwned(slug, ownerId);
        if (!STORAGE_R2.equals(gallery.getStorage())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Only R2-backed galleries can delete photos.");
        }
        if (photoId == null || photoId.isBlank() || photoId.contains("/") || photoId.contains("..")) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Not found");
        }

        r2.deleteGalleryPhoto(ownerId, slug, photoId);

        try {
            List<PhotoResponse> metadata = r2.listGalleryPhotoMetadata(ownerId, slug);
            gallery.setPhotosJson(toJson(metadata));
            galleries.save(gallery);
        } catch (RuntimeException ignored) {
            // Listing refresh is best-effort; the object is already gone.
        }
    }

    @Transactional(readOnly = true)
    public Gallery require(String slug, boolean includeUnpublished) {
        Gallery gallery = galleries.findBySlug(slug)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Not found"));
        if (!includeUnpublished && !gallery.isPublished()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Not found");
        }
        return gallery;
    }

    @Transactional(readOnly = true)
    public Gallery requireOwned(String slug, Long ownerId) {
        return galleries.findBySlugAndOwnerId(slug, ownerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Not found"));
    }

    @Transactional(readOnly = true)
    public GalleryPublicResponse publicResponse(Gallery gallery) {
        return new GalleryPublicResponse(
                gallery.getSlug(),
                gallery.getTitle(),
                gallery.getClient(),
                gallery.getCreatedAt(),
                gallery.getTemplate(),
                isProtected(gallery),
                toPhotos(gallery.getPhotosJson()).size());
    }

    /** True when the gallery requires an access code. */
    public boolean isProtected(Gallery gallery) {
        String stored = gallery.getPassword();
        return stored != null && !stored.isBlank();
    }

    /**
     * Checks a submitted access code against the stored BCrypt hash. Plaintext
     * values (legacy rows) are still accepted and compared in constant time.
     */
    public boolean passwordMatches(Gallery gallery, String raw) {
        String stored = gallery.getPassword();
        if (stored == null || stored.isBlank() || raw == null) {
            return false;
        }
        if (stored.startsWith("$2a$") || stored.startsWith("$2b$") || stored.startsWith("$2y$")) {
            return passwordEncoder.matches(raw, stored);
        }
        return MessageDigest.isEqual(
                raw.getBytes(StandardCharsets.UTF_8),
                stored.getBytes(StandardCharsets.UTF_8));
    }

    @Transactional(readOnly = true)
    public List<PhotoResponse> photos(Gallery gallery) {
        if (STORAGE_R2.equals(gallery.getStorage())) {
            Long ownerId = gallery.getOwnerId();
            try {
                if (ownerId == null || ownerId <= 0) {
                    throw new IllegalStateException("Missing gallery owner");
                }
                return r2.listGalleryPhotos(ownerId, gallery.getSlug());
            } catch (RuntimeException ignored) {
                if (ownerId == null || ownerId <= 0) {
                    return List.of();
                }
                return r2.signGalleryPhotos(ownerId, gallery.getSlug(), toPhotos(gallery.getPhotosJson()));
            }
        }
        try {
            GDriveService.FolderLink link = GDriveService.parseFolderLink(gallery.getDriveUrl());
            List<PhotoResponse> photos = gdrive.listFolderFilesCached(
                    gallery.getFolderId(), link == null ? null : link.resourceKey());
            return driveProxyPhotos(gallery.getSlug(), photos);
        } catch (RuntimeException ignored) {
            return driveProxyPhotos(gallery.getSlug(), toPhotos(gallery.getPhotosJson()));
        }
    }

    public GalleryResponse response(Gallery gallery, List<PhotoResponse> photos) {
        return new GalleryResponse(
                gallery.getSlug(),
                gallery.getTitle(),
                gallery.getClient(),
                gallery.getDriveUrl(),
                null,
                gallery.getTemplate(),
                gallery.getStorage(),
                gallery.isPublished(),
                gallery.getCreatedAt(),
                photos.size(),
                "/gallery/" + gallery.getSlug(),
                "/client/" + gallery.getSlug());
    }

    public List<PhotoResponse> toPhotos(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<PhotoResponse> parsed = mapper.readValue(json, new TypeReference<>() {
            });
            return parsed == null ? List.of() : parsed;
        } catch (Exception ignored) {
            return List.of();
        }
    }

    private String toJson(List<PhotoResponse> photos) {
        try {
            return mapper.writeValueAsString(photos);
        } catch (Exception error) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not store photos");
        }
    }

    private String hashPassword(String raw) {
        return passwordEncoder.encode(raw);
    }

    private static long requireOwner(Gallery gallery) {
        Long ownerId = gallery.getOwnerId();
        if (ownerId == null || ownerId <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR, "Gallery owner is missing");
        }
        return ownerId;
    }

    private static List<PhotoResponse> driveProxyPhotos(String slug, List<PhotoResponse> photos) {
        List<PhotoResponse> proxied = new ArrayList<>();
        if (photos == null) {
            return proxied;
        }
        for (PhotoResponse photo : photos) {
            proxied.add(new PhotoResponse(
                    photo.id(),
                    photo.name(),
                    photo.mimeType(),
                    proxyUrl(slug, photo.id(), "thumb"),
                    proxyUrl(slug, photo.id(), "full"),
                    proxyDownloadUrl(slug, photo.id()),
                    photo.size()));
        }
        return proxied;
    }

    private String uniqueSlug(String input) {
        String base = slugify(input);
        String slug = base;
        int n = 2;
        while (galleries.existsBySlug(slug)) {
            slug = base + "-" + n++;
        }
        return slug;
    }

    private static String slugify(String input) {
        String base = trim(input).toLowerCase()
                .replaceAll("[^a-z0-9\\s-]", "")
                .replaceAll("[\\s_]+", "-")
                .replaceAll("-+", "-")
                .replaceAll("^-|-$", "");
        return base.isBlank() ? "gallery" : base;
    }

    private static String normalizeTemplate(String template) {
        return template != null && TEMPLATES.contains(template) ? template : "studio";
    }

    private static String normalizeStorage(String storage) {
        return STORAGE_R2.equals(storage == null ? "" : storage.trim().toLowerCase()) ? STORAGE_R2 : "drive";
    }

    private static String proxyUrl(String slug, String id, String size) {
        // The browser reaches the backend through the Next.js /api/gallery rewrite.
        StringBuilder url = new StringBuilder("/api/gallery/")
                .append(encodeUrl(slug))
                .append("/image/")
                .append(encodeUrl(id));
        if (size != null) {
            url.append("?size=").append(size);
        }
        return url.toString();
    }

    private static String proxyDownloadUrl(String slug, String id) {
        return "/api/gallery/" + encodeUrl(slug) + "/image/" + encodeUrl(id) + "?dl=1";
    }

    private static String encodeUrl(String value) {
        try {
            return java.net.URLEncoder.encode(value, java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception error) {
            return value;
        }
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }
}
