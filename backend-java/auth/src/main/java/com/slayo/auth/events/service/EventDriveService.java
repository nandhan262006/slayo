package com.slayo.auth.events.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Google Drive API v3 client for events. Uses the server-side API key for
 * public folders, or an OAuth access token for private folders.
 */
@Service
public class EventDriveService {

    private static final String DRIVE_API = "https://www.googleapis.com/drive/v3";
    private static final String LIST_FIELDS =
            "files(id,name,mimeType,size,modifiedTime,md5Checksum),nextPageToken";
    private static final int MAX_PAGES = 200;

    /** Raster photo types only. SVG and other active formats are never imported or served. */
    private static final Set<String> SUPPORTED_MIME = Set.of(
            "image/jpeg", "image/png", "image/webp", "image/gif", "image/avif",
            "image/heic", "image/heif", "image/bmp", "image/tiff");

    /** Returns the normalized MIME type if it is a safe photo type, otherwise null. */
    public static String safeImageMime(String mimeType) {
        if (mimeType == null) {
            return null;
        }
        String normalized = mimeType.trim().toLowerCase();
        int semicolon = normalized.indexOf(';');
        if (semicolon >= 0) {
            normalized = normalized.substring(0, semicolon).trim();
        }
        return SUPPORTED_MIME.contains(normalized) ? normalized : null;
    }

    public record DriveFile(
            String id,
            String name,
            String mimeType,
            Long size,
            String modifiedTime,
            String md5Checksum
    ) {
    }

    public static class DriveException extends RuntimeException {

        private final int status;
        private final boolean retryable;

        public DriveException(String message, int status, boolean retryable) {
            super(message);
            this.status = status;
            this.retryable = retryable;
        }

        public int status() {
            return status;
        }

        public boolean isRetryable() {
            return retryable;
        }
    }

    private final ObjectMapper mapper;
    private final String apiKey;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(20))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    public EventDriveService(
            ObjectMapper mapper,
            @Value("${slayo.gdrive.api-key:}") String apiKey) {
        this.mapper = mapper;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
    }

    public boolean apiKeyConfigured() {
        return !apiKey.isBlank();
    }

    /** Lists every supported image inside a Drive folder, handling pagination. */
    public List<DriveFile> listImages(String folderId, String accessToken) {
        if (folderId == null || folderId.isBlank()) {
            throw new DriveException("Google Drive folder link is not valid.", 400, false);
        }
        String query = "'" + folderId + "' in parents and trashed = false and mimeType contains 'image/'";
        List<DriveFile> files = new ArrayList<>();
        String pageToken = null;
        for (int page = 0; page < MAX_PAGES; page++) {
            StringBuilder url = new StringBuilder(DRIVE_API)
                    .append("/files?q=").append(encode(query))
                    .append("&fields=").append(encode(LIST_FIELDS))
                    .append("&pageSize=1000")
                    .append("&orderBy=").append(encode("name"))
                    .append("&supportsAllDrives=true")
                    .append("&includeItemsFromAllDrives=true");
            if (pageToken != null && !pageToken.isBlank()) {
                url.append("&pageToken=").append(encode(pageToken));
            }
            HttpResponse<byte[]> response = send(
                    withAuth(url.toString(), accessToken), accessToken, Duration.ofSeconds(45));
            if (response.statusCode() != 200) {
                throw errorFrom(response.statusCode(), response.body(), accessToken != null);
            }

            JsonNode root;
            try {
                root = mapper.readTree(response.body());
            } catch (RuntimeException error) {
                throw new DriveException(
                        "Google Drive returned an unexpected response. Try again.", 502, true);
            }
            for (JsonNode file : root.path("files")) {
                String id = file.path("id").asText("");
                String mimeType = safeImageMime(file.path("mimeType").asText(""));
                if (id.isBlank() || mimeType == null) {
                    continue;
                }
                String name = file.path("name").asText("photo");
                Long size = file.hasNonNull("size") ? file.path("size").asLong() : null;
                String modified = file.hasNonNull("modifiedTime")
                        ? file.path("modifiedTime").asText() : null;
                String md5 = file.hasNonNull("md5Checksum")
                        ? file.path("md5Checksum").asText() : null;
                files.add(new DriveFile(id, name, mimeType, size, modified, md5));
            }

            pageToken = root.path("nextPageToken").asText(null);
            if (pageToken == null || pageToken.isBlank()) {
                break;
            }
        }
        return files;
    }

    /** Downloads the original image bytes for one Drive file. */
    public byte[] download(String fileId, String accessToken) {
        String base = DRIVE_API + "/files/" + encode(fileId) + "?alt=media&supportsAllDrives=true";
        HttpResponse<byte[]> response = send(
                withAuth(base, accessToken), accessToken, Duration.ofSeconds(120));
        if (response.statusCode() != 200) {
            throw errorFrom(response.statusCode(), response.body(), accessToken != null);
        }
        return response.body();
    }

    private String withAuth(String url, String accessToken) {
        if (accessToken != null && !accessToken.isBlank()) {
            return url;
        }
        if (apiKey.isBlank()) {
            throw new DriveException(
                    "Google Drive is not set up. Connect your Google Drive account to use event galleries.",
                    502, false);
        }
        return url + (url.contains("?") ? "&" : "?") + "key=" + encode(apiKey);
    }

    private HttpResponse<byte[]> send(String url, String accessToken, Duration timeout) {
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                    .timeout(timeout)
                    .GET();
            if (accessToken != null && !accessToken.isBlank()) {
                builder.header("Authorization", "Bearer " + accessToken);
            }
            return http.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
        } catch (IOException | InterruptedException error) {
            if (error instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new DriveException(
                    "Could not reach Google Drive. Check the connection and try again.", 502, true);
        }
    }

    private static DriveException errorFrom(int status, byte[] body, boolean viaOauth) {
        String raw = body == null ? "" : new String(body, StandardCharsets.UTF_8);
        String lower = raw.toLowerCase();
        boolean rateLimited = status == 429
                || lower.contains("ratelimitexceeded")
                || lower.contains("userratelimitexceeded")
                || lower.contains("rate limit");
        if (rateLimited) {
            return new DriveException(
                    "Google Drive is busy right now. Slayo will try again shortly.", 429, true);
        }
        if (status == 401) {
            return new DriveException(
                    "Google Drive authorization expired. Connect your Google Drive account again.",
                    401, false);
        }
        if (status == 400 && (lower.contains("api key") || lower.contains("keyinvalid"))) {
            return new DriveException(
                    "Google Drive is not set up correctly on the server. Contact Slayo support.",
                    502, false);
        }
        if (status == 403 || status == 404) {
            if (viaOauth) {
                return new DriveException(
                        "Slayo cannot open this Google Drive folder with the connected account. "
                                + "Check that the folder exists and that this Google account can view it.",
                        403, false);
            }
            return new DriveException(
                    "Slayo cannot open this Google Drive folder. Share it as \"Anyone with the link\" "
                            + "(Viewer), or connect your Google Drive account for private folders.",
                    403, false);
        }
        boolean retryable = status >= 500;
        return new DriveException(
                "Google Drive could not be reached. Try again in a moment.", 502, retryable);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
