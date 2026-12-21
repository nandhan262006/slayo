package com.slayo.auth.events.service;

import com.slayo.auth.events.model.Event;
import com.slayo.auth.events.model.EventImage;
import com.slayo.auth.events.repository.EventImageRepository;
import com.slayo.auth.events.repository.EventRepository;
import com.slayo.auth.gallery.service.R2StorageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Background import and Drive synchronization for events. One sync runs per
 * event at a time; each image is downloaded, uploaded to R2, and tracked in
 * the database so the job is idempotent and safe to retry.
 */
@Service
public class EventSyncService {

    private static final Logger log = LoggerFactory.getLogger(EventSyncService.class);
    private static final int MAX_ATTEMPTS = 3;
    private static final Pattern SAFE_KEY = Pattern.compile("[A-Za-z0-9_-]+");

    private final EventRepository events;
    private final EventImageRepository images;
    private final EventDriveService drive;
    private final DriveOAuthService driveOAuth;
    private final R2StorageService r2;
    private final Set<Long> running = ConcurrentHashMap.newKeySet();

    public EventSyncService(
            EventRepository events,
            EventImageRepository images,
            EventDriveService drive,
            DriveOAuthService driveOAuth,
            R2StorageService r2) {
        this.events = events;
        this.images = images;
        this.drive = drive;
        this.driveOAuth = driveOAuth;
        this.r2 = r2;
    }

    @Async("eventSyncExecutor")
    public void syncAsync(Long eventId) {
        if (eventId == null || !running.add(eventId)) {
            return;
        }
        try {
            syncNow(eventId);
        } catch (RuntimeException error) {
            log.error("Event {} sync failed unexpectedly", eventId, error);
            markError(eventId, friendly(error));
        } finally {
            running.remove(eventId);
        }
    }

    private void syncNow(Long eventId) {
        Event event = events.findById(eventId).orElse(null);
        if (event == null) {
            return;
        }
        boolean initial = event.getLastSyncedAt() == null || "pending".equals(event.getSyncStatus());
        String runningStatus = initial ? "importing" : "syncing";
        events.updateProgress(eventId, runningStatus, event.getSyncTotal(), 0, null, OffsetDateTime.now());

        String accessToken;
        try {
            accessToken = accessTokenFor(event.getStudioId());
        } catch (RuntimeException authError) {
            markError(eventId, friendly(authError));
            return;
        }

        List<EventDriveService.DriveFile> files;
        try {
            files = withRetry("list folder", () ->
                    drive.listImages(event.getDriveFolderId(), accessToken));
        } catch (RuntimeException listError) {
            log.warn("Event {} folder listing failed: {}", eventId, listError.getMessage());
            markError(eventId, friendly(listError));
            return;
        }

        if (!events.existsById(eventId)) {
            cleanupDeletedEvent(event);
            return;
        }

        Map<String, EventImage> existing = new HashMap<>();
        for (EventImage image : images.findAllByEventIdOrderByIdAsc(eventId)) {
            existing.put(image.getDriveFileId(), image);
        }
        Set<String> seen = new HashSet<>();
        int total = files.size();
        int processed = 0;
        int failures = 0;
        String lastFailure = null;
        for (EventDriveService.DriveFile file : files) {
            if (!events.existsById(eventId)) {
                cleanupDeletedEvent(event);
                return;
            }
            seen.add(file.id());
            processed++;
            try {
                processFile(event, file, existing.get(file.id()), accessToken);
            } catch (EventDeletedException deleted) {
                cleanupDeletedEvent(event);
                return;
            } catch (RuntimeException fileError) {
                if (!events.existsById(eventId)) {
                    cleanupDeletedEvent(event);
                    return;
                }
                failures++;
                lastFailure = friendly(fileError);
                log.warn("Event {} image {} failed: {}", eventId, file.id(), fileError.getMessage());
                markImageFailed(eventId, file.id(), lastFailure);
            }
            events.updateProgress(
                    eventId, runningStatus, total, processed,
                    failures > 0
                            ? failures + " photo(s) failed. Slayo will retry them on the next sync."
                            : null,
                    OffsetDateTime.now());
        }

        if (!events.existsById(eventId)) {
            cleanupDeletedEvent(event);
            return;
        }

        // Files no longer in Drive are hidden, but their R2 objects are kept.
        for (EventImage image : existing.values()) {
            if (!seen.contains(image.getDriveFileId()) && !"removed".equals(image.getStatus())) {
                image.setStatus("removed");
                image.setLastError(null);
                images.save(image);
            }
        }

        int imported = (int) images.countByEventIdAndStatus(eventId, "imported");
        String summaryError = failures > 0
                ? failures + " photo(s) failed to import. Slayo will retry them on the next sync."
                : null;
        OffsetDateTime now = OffsetDateTime.now();
        events.updateCompleted(eventId, "ready", imported, total, processed, now, summaryError, now);
        log.info("Event {} sync finished: {} imported, {} total, {} failed",
                eventId, imported, total, failures);
    }

    private void processFile(
            Event event,
            EventDriveService.DriveFile file,
            EventImage existing,
            String accessToken) {
        boolean hasKey = existing != null
                && existing.getR2ObjectKey() != null
                && !existing.getR2ObjectKey().isBlank();
        if (existing != null && "imported".equals(existing.getStatus())
                && hasKey && unchanged(existing, file)) {
            if (metadataChanged(existing, file)) {
                applyFile(existing, file);
                images.save(existing);
            }
            return;
        }

        EventImage image = existing;
        if (image == null) {
            image = new EventImage();
            image.setEventId(event.getId());
            image.setDriveFileId(file.id());
            applyFile(image, file);
            image.setStatus("pending");
            image = images.save(image);
        }

        byte[] bytes = withRetry("download " + file.name(), () ->
                drive.download(file.id(), accessToken));
        String key = hasKey
                ? existing.getR2ObjectKey()
                : objectKey(event.getSlug(), file.id());
        withRetry("upload " + file.name(), () -> {
            r2.putObject(key, bytes, file.mimeType());
            return key;
        });

        if (!events.existsById(event.getId())) {
            // The event was deleted while this sync was running. Do not keep orphan rows or files.
            try {
                r2.delete(key);
            } catch (RuntimeException ignored) {
                // Best effort cleanup.
            }
            throw new EventDeletedException();
        }

        applyFile(image, file);
        image.setR2ObjectKey(key);
        image.setStatus("imported");
        image.setLastError(null);
        images.save(image);
    }

    /** Stops a sync whose event was deleted: removes the R2 folder and any rows the sync created. */
    private void cleanupDeletedEvent(Event event) {
        try {
            r2.deletePrefix("events/" + event.getSlug() + "/");
        } catch (RuntimeException ignored) {
            // Best effort cleanup.
        }
        try {
            images.deleteAllByEventId(event.getId());
        } catch (RuntimeException ignored) {
            // Best effort cleanup.
        }
        log.info("Event {} was deleted during sync; stopped the sync", event.getId());
    }

    private static class EventDeletedException extends RuntimeException {
        EventDeletedException() {
            super(null, null, false, false);
        }
    }

    private static boolean unchanged(EventImage image, EventDriveService.DriveFile file) {
        if (image.getModifiedTime() != null && file.modifiedTime() != null
                && !image.getModifiedTime().equals(file.modifiedTime())) {
            return false;
        }
        if (image.getMd5Checksum() != null && file.md5Checksum() != null
                && !image.getMd5Checksum().equals(file.md5Checksum())) {
            return false;
        }
        if (image.getModifiedTime() == null && image.getMd5Checksum() == null
                && image.getFileSize() != null && file.size() != null
                && !image.getFileSize().equals(file.size())) {
            return false;
        }
        return true;
    }

    private static boolean metadataChanged(EventImage image, EventDriveService.DriveFile file) {
        return !Objects.equals(image.getFileName(), file.name())
                || !Objects.equals(image.getMimeType(), file.mimeType())
                || !Objects.equals(image.getFileSize(), file.size())
                || !Objects.equals(image.getModifiedTime(), file.modifiedTime())
                || !Objects.equals(image.getMd5Checksum(), file.md5Checksum());
    }

    private static void applyFile(EventImage image, EventDriveService.DriveFile file) {
        image.setFileName(truncate(file.name() == null || file.name().isBlank() ? "photo" : file.name(), 480));
        image.setMimeType(file.mimeType() == null ? "image/jpeg" : file.mimeType());
        image.setFileSize(file.size());
        image.setModifiedTime(file.modifiedTime());
        image.setMd5Checksum(file.md5Checksum());
    }

    private String accessTokenFor(Long studioId) {
        if (driveOAuth.connected(studioId)) {
            try {
                return driveOAuth.accessToken(studioId);
            } catch (RuntimeException error) {
                if (drive.apiKeyConfigured()) {
                    // Public folders still work with the API key if the OAuth link expired.
                    return null;
                }
                throw error;
            }
        }
        if (!drive.apiKeyConfigured()) {
            throw new IllegalStateException(
                    "Google Drive is not set up. Connect your Google Drive account to sync this folder.");
        }
        return null;
    }

    private void markImageFailed(Long eventId, String driveFileId, String message) {
        images.findByEventIdAndDriveFileId(eventId, driveFileId).ifPresent(image -> {
            if (!"imported".equals(image.getStatus())) {
                image.setStatus("failed");
                image.setLastError(truncate(message, 480));
                images.save(image);
            }
        });
    }

    private void markError(Long eventId, String message) {
        try {
            String text = message == null || message.isBlank()
                    ? "Google Drive sync failed. Try again shortly."
                    : truncate(message, 950);
            events.updateError(eventId, "error", text, OffsetDateTime.now());
        } catch (RuntimeException ignored) {
            // Best effort; the event keeps its previous state.
        }
    }

    private <T> T withRetry(String label, Supplier<T> action) {
        RuntimeException last = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                return action.get();
            } catch (RuntimeException error) {
                last = error;
                boolean retryable = !(error instanceof EventDriveService.DriveException driveError)
                        || driveError.isRetryable();
                if (!retryable || attempt == MAX_ATTEMPTS) {
                    throw error;
                }
                long waitMs = 800L * attempt * attempt;
                log.info("Retrying {} (attempt {}) after {} ms: {}",
                        label, attempt + 1, waitMs, error.getMessage());
                try {
                    Thread.sleep(waitMs);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw error;
                }
            }
        }
        throw last == null ? new IllegalStateException("Retry failed") : last;
    }

    private static String friendly(RuntimeException error) {
        if (error == null) {
            return "Google Drive sync failed. Try again shortly.";
        }
        String message = error.getMessage();
        return message == null || message.isBlank()
                ? "Google Drive sync failed. Try again shortly."
                : message;
    }

    private static String objectKey(String slug, String driveFileId) {
        String safe = SAFE_KEY.matcher(driveFileId).matches() ? driveFileId : driveFileId.replaceAll("[^A-Za-z0-9_-]", "_");
        return "events/" + slug + "/" + safe;
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
