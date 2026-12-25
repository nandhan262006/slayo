package com.slayo.auth.events.service;

import com.slayo.auth.events.dto.EventCreateRequest;
import com.slayo.auth.events.dto.EventPhotoResponse;
import com.slayo.auth.events.dto.EventPhotosPage;
import com.slayo.auth.events.dto.EventPublicResponse;
import com.slayo.auth.events.dto.EventRenameRequest;
import com.slayo.auth.events.dto.EventResponse;
import com.slayo.auth.events.dto.EventsConfigResponse;
import com.slayo.auth.events.model.Event;
import com.slayo.auth.events.model.EventImage;
import com.slayo.auth.events.repository.EventImageRepository;
import com.slayo.auth.events.repository.EventRepository;
import com.slayo.auth.events.repository.GoogleDriveConnectionRepository;
import com.slayo.auth.gallery.service.GDriveService;
import com.slayo.auth.gallery.service.R2Keys;
import com.slayo.auth.gallery.service.R2StorageService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.List;

@Service
public class EventService {

    private static final String STATUS_IMPORTED = "imported";
    private static final int DIRECTORY_PAGE_SIZE = 24;
    private static final int MAX_PAGE_SIZE = 100;

    private final EventRepository events;
    private final EventImageRepository images;
    private final GoogleDriveConnectionRepository connections;
    private final R2StorageService r2;
    private final EventDriveService drive;
    private final DriveOAuthService driveOAuth;
    private final EventSyncService syncService;

    public EventService(
            EventRepository events,
            EventImageRepository images,
            GoogleDriveConnectionRepository connections,
            R2StorageService r2,
            EventDriveService drive,
            DriveOAuthService driveOAuth,
            EventSyncService syncService) {
        this.events = events;
        this.images = images;
        this.connections = connections;
        this.r2 = r2;
        this.drive = drive;
        this.driveOAuth = driveOAuth;
        this.syncService = syncService;
    }

    @Transactional(readOnly = true)
    public List<EventResponse> list(Long studioId) {
        return events.findAllByStudioIdOrderByCreatedAtDesc(studioId).stream()
                .map(this::response)
                .toList();
    }

    public EventResponse create(Long studioId, EventCreateRequest request) {
        String name = trim(request == null ? null : request.name());
        if (name.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Event name is required.");
        }
        if (name.length() > 200) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Event name is too long.");
        }
        String driveUrl = trim(request.driveUrl());
        if (driveUrl.length() > 1000) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Google Drive folder link is too long.");
        }
        GDriveService.FolderLink link = GDriveService.parseFolderLink(driveUrl);
        if (link == null || link.id() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Paste a valid Google Drive folder link.");
        }
        if (!r2.configured()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Cloudflare R2 storage is not configured. Ask Slayo support to set it up.");
        }

        String accessToken;
        List<EventDriveService.DriveFile> files;
        try {
            accessToken = accessTokenFor(studioId);
            files = drive.listImages(link.id(), accessToken);
        } catch (EventDriveService.DriveException error) {
            throw new ResponseStatusException(
                    error.isRetryable() ? HttpStatus.BAD_GATEWAY : HttpStatus.BAD_REQUEST,
                    error.getMessage());
        } catch (RuntimeException error) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    error.getMessage() == null
                            ? "Could not open that Google Drive folder."
                            : error.getMessage());
        }
        if (files.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "No image files found in that folder. Add supported photos, then try again.");
        }

        Event event = new Event();
        event.setStudioId(studioId);
        event.setName(name);
        event.setSlug(uniqueSlug(name));
        event.setDriveFolderId(link.id());
        event.setDriveFolderUrl(driveUrl);
        event.setSyncStatus("pending");
        event.setSyncTotal(files.size());
        Event saved = events.save(event);

        syncService.syncAsync(saved.getId());
        return response(saved);
    }

    public EventResponse rename(Long id, Long studioId, EventRenameRequest request) {
        String name = trim(request == null ? null : request.name());
        if (name.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Event name is required.");
        }
        if (name.length() > 200) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Event name is too long.");
        }
        int updated = events.rename(id, studioId, name, OffsetDateTime.now());
        if (updated == 0) {
            throw notFound();
        }
        return response(requireOwned(id, studioId));
    }

    @Transactional
    public boolean delete(Long id, Long studioId) {
        Event event = events.findByIdAndStudioId(id, studioId).orElse(null);
        if (event == null) {
            return false;
        }
        deleteStoredObjects(event);
        images.deleteAllByEventId(event.getId());
        events.delete(event);
        return true;
    }

    @Transactional
    public void deleteAllForOwner(Long studioId) {
        for (Event event : events.findAllByStudioIdOrderByCreatedAtDesc(studioId)) {
            deleteStoredObjects(event);
            images.deleteAllByEventId(event.getId());
            events.delete(event);
        }
        connections.deleteByOwnerId(studioId);
    }

    public EventResponse requestSync(Long id, Long studioId) {
        Event event = requireOwned(id, studioId);
        syncService.syncAsync(event.getId());
        return response(event);
    }

    @Transactional(readOnly = true)
    public EventsConfigResponse config(Long studioId) {
        return new EventsConfigResponse(
                drive.apiKeyConfigured() || driveOAuth.configured(),
                r2.configured(),
                driveOAuth.connected(studioId),
                driveOAuth.configured());
    }

    public String driveConnectUrl(Long studioId) {
        return driveOAuth.consentUrl(studioId);
    }

    /* ------------------------------------------------------------------ */
    /* Public gallery                                                     */
    /* ------------------------------------------------------------------ */

    public EventPublicResponse publicMeta(String slug) {
        Event event = events.findBySlug(slug).orElseThrow(EventService::notFound);
        return new EventPublicResponse(
                event.getSlug(),
                event.getName(),
                event.getCreatedAt(),
                event.getLastSyncedAt(),
                images.countByEventIdAndStatus(event.getId(), STATUS_IMPORTED));
    }

    public EventPhotosPage publicPhotos(String slug, int page, int pageSize) {
        Event event = events.findBySlug(slug).orElseThrow(EventService::notFound);
        int safeSize = pageSize <= 0 ? DIRECTORY_PAGE_SIZE : Math.min(pageSize, MAX_PAGE_SIZE);
        int safePage = Math.max(1, page);
        Page<EventImage> result = images.findByEventIdAndStatusOrderByIdAsc(
                event.getId(), STATUS_IMPORTED, PageRequest.of(safePage - 1, safeSize));
        List<EventPhotoResponse> photos = result.getContent().stream()
                .map((image) -> photoResponse(event, image))
                .toList();
        return new EventPhotosPage(
                photos,
                safePage,
                safeSize,
                result.getTotalElements(),
                result.hasNext(),
                event.getLastSyncedAt());
    }

    /* ------------------------------------------------------------------ */
    /* Helpers                                                            */
    /* ------------------------------------------------------------------ */

    private Event requireOwned(Long id, Long studioId) {
        return events.findByIdAndStudioId(id, studioId).orElseThrow(EventService::notFound);
    }

    private String accessTokenFor(Long studioId) {
        if (driveOAuth.connected(studioId)) {
            try {
                return driveOAuth.accessToken(studioId);
            } catch (RuntimeException error) {
                if (drive.apiKeyConfigured()) {
                    return null;
                }
                throw error;
            }
        }
        if (!drive.apiKeyConfigured()) {
            throw new IllegalStateException(
                    "Google Drive is not set up. Connect your Google Drive account to import private folders.");
        }
        return null;
    }

    private void deleteStoredObjects(Event event) {
        try {
            r2.deleteEvent(event.getStudioId(), event.getSlug());
        } catch (RuntimeException ignored) {
            // The database rows still go away; a failed R2 cleanup must not block it.
        }
    }

    private EventResponse response(Event event) {
        int count = (int) images.countByEventIdAndStatus(event.getId(), STATUS_IMPORTED);
        EventImage cover = event.getCoverImageId() == null
                ? null
                : images.findByIdAndEventId(event.getCoverImageId(), event.getId())
                        .filter(image -> STATUS_IMPORTED.equals(image.getStatus()))
                        .orElse(null);
        if (cover == null) {
            cover = images.findFirstByEventIdAndStatusOrderByIdAsc(event.getId(), STATUS_IMPORTED)
                    .orElse(null);
        }
        Long coverId = cover == null ? null : cover.getId();
        String coverUrl = null;
        if (cover != null) {
            try {
                coverUrl = r2.presignGet(R2Keys.eventThumb(
                        event.getStudioId(), event.getSlug(), cover.getDriveFileId()));
            } catch (RuntimeException ignored) {
                // Cover is optional; keep the studio list usable if signing fails.
            }
        }
        return new EventResponse(
                event.getId(),
                event.getName(),
                event.getSlug(),
                event.getDriveFolderId(),
                event.getDriveFolderUrl(),
                event.getSyncStatus(),
                event.getLastSyncedAt(),
                event.getLastSyncError(),
                event.getCreatedAt(),
                event.getUpdatedAt(),
                count,
                event.getSyncProcessed(),
                event.getSyncTotal(),
                coverId,
                coverUrl,
                "/g/" + event.getSlug());
    }

    private EventPhotoResponse photoResponse(Event event, EventImage image) {
        long studioId = event.getStudioId();
        String slug = event.getSlug();
        String driveFileId = image.getDriveFileId();
        String originalKey = image.getR2ObjectKey() != null && !image.getR2ObjectKey().isBlank()
                ? image.getR2ObjectKey()
                : R2Keys.eventOriginal(studioId, slug, driveFileId);
        return new EventPhotoResponse(
                image.getId(),
                image.getFileName(),
                image.getMimeType(),
                r2.presignGet(R2Keys.eventThumb(studioId, slug, driveFileId)),
                r2.presignGet(R2Keys.eventView(studioId, slug, driveFileId)),
                r2.presignDownload(originalKey, image.getFileName()),
                image.getFileSize(),
                image.getModifiedTime());
    }

    private String uniqueSlug(String input) {
        String base = slugify(input);
        if (base.length() > 180) {
            base = base.substring(0, 180).replaceAll("-+$", "");
            if (base.isBlank()) {
                base = "event";
            }
        }
        String slug = base;
        int n = 2;
        while (events.existsBySlug(slug)) {
            slug = base + "-" + n++;
        }
        return slug;
    }

    private static String slugify(String input) {
        String base = trim(input).toLowerCase()
                .replaceAll("[^a-z0-9\\s-]", "")
                .replaceAll("[\\s_]+", "-")
                .replaceAll("-+", "-")
                .replaceAll("^-|-+$", "");
        return base.isBlank() ? "event" : base;
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Not found");
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }
}
