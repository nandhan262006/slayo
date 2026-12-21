package com.slayo.auth.gallery.service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.slayo.auth.gallery.dto.PhotoResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;
import org.springframework.web.server.ResponseStatusException;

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
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Google Drive read-only integration. Public folders work without any API key;
 * an optional API key switches to the official Drive API when available.
 */
@Service
public class GDriveService {

    private static final String DRIVE_FILES = "https://www.googleapis.com/drive/v3/files";
    private static final String DRIVE_EMBEDDED = "https://drive.google.com/embeddedfolderview?id=";
    private static final Pattern FOLDER_PATTERN = Pattern.compile(
            "drive\\.google\\.com/(?:drive/)?(?:u/\\d+/)?folders/([\\w-]{10,})",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern RAW_FOLDER = Pattern.compile("^[a-zA-Z0-9_-]{20,}$");
    private static final Pattern RESOURCE_KEY = Pattern.compile("[?&]resourcekey=([A-Za-z0-9_-]+)");
    private static final Pattern ENTRY_PATTERN = Pattern.compile(
            "<div class=\"flip-entry\" id=\"entry-([A-Za-z0-9_-]+)\"([\\s\\S]*?)(?=<div class=\"flip-entry\" id=\"entry-|\\z)");
    private static final Pattern HREF_PATTERN = Pattern.compile("<a href=\"([^\"]+)\"");
    private static final Pattern TITLE_PATTERN = Pattern.compile(
            "class=\"flip-entry-title\"[^>]*>([\\s\\S]*?)</div>");
    private static final Pattern ICON_TYPE_PATTERN = Pattern.compile(
            "drive-thirdparty\\.googleusercontent\\.com/16/type/([^\"'?]+)");
    private static final long CACHE_MS = 2 * 60 * 1000;

    private record CacheEntry(long ts, List<PhotoResponse> photos) {
    }

    public record FolderLink(String id, String resourceKey) {
    }

    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();
    private final ObjectMapper mapper;
    private final String apiKey;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(20))
            .followRedirects(HttpClient.Redirect.ALWAYS)
            .build();

    public GDriveService(
            ObjectMapper mapper,
            @Value("${slayo.gdrive.api-key:}") String apiKey) {
        this.mapper = mapper;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
    }

    public boolean configured() {
        return true;
    }

    public static FolderLink parseFolderLink(String input) {
        if (input == null) {
            return null;
        }
        String trimmed = input.trim();
        String id = null;
        Matcher match = FOLDER_PATTERN.matcher(trimmed);
        if (match.find()) {
            id = match.group(1);
        } else if (RAW_FOLDER.matcher(trimmed).matches()) {
            id = trimmed;
        }
        if (id == null) {
            return null;
        }
        Matcher key = RESOURCE_KEY.matcher(trimmed);
        return new FolderLink(id, key.find() ? key.group(1) : null);
    }

    public static String parseFolderId(String input) {
        FolderLink link = parseFolderLink(input);
        return link == null ? null : link.id();
    }

    public static String thumbUrl(String id, int width) {
        return thumbUrl(id, width, null);
    }

    public static String thumbUrl(String id, int width, String resourceKey) {
        return "https://drive.google.com/thumbnail?id=" + encode(id) + "&sz=w" + width + keySuffix(resourceKey);
    }

    public static String viewUrl(String id, int width) {
        return thumbUrl(id, width, null);
    }

    public static String viewUrl(String id, int width, String resourceKey) {
        return thumbUrl(id, width, resourceKey);
    }

    public static String downloadUrl(String id) {
        return downloadUrl(id, null);
    }

    public static String downloadUrl(String id, String resourceKey) {
        return "https://drive.google.com/uc?export=download&id=" + encode(id) + keySuffix(resourceKey);
    }

    public List<PhotoResponse> listFolderFilesCached(String folderId) {
        return listFolderFilesCached(folderId, null);
    }

    public List<PhotoResponse> listFolderFilesCached(String folderId, String resourceKey) {
        String key = cacheKey(folderId, resourceKey);
        CacheEntry hit = cache.get(key);
        if (hit != null && System.currentTimeMillis() - hit.ts() < CACHE_MS) {
            return hit.photos();
        }
        List<PhotoResponse> photos = listFolderFiles(folderId, resourceKey);
        cache.put(key, new CacheEntry(System.currentTimeMillis(), photos));
        return photos;
    }

    public void invalidate(String folderId) {
        invalidate(folderId, null);
    }

    public void invalidate(String folderId, String resourceKey) {
        cache.remove(cacheKey(folderId, resourceKey));
    }

    public List<PhotoResponse> listFolderFiles(String folderId) {
        return listFolderFiles(folderId, null);
    }

    public List<PhotoResponse> listFolderFiles(String folderId, String resourceKey) {
        if (folderId == null || folderId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Google Drive folder ID is missing");
        }
        if (!apiKey.isBlank()) {
            return listViaApi(folderId);
        }
        return listViaEmbedded(folderId, resourceKey);
    }

    private List<PhotoResponse> listViaEmbedded(String folderId, String resourceKey) {
        String html = fetchHtml(DRIVE_EMBEDDED + encode(folderId) + keySuffix(resourceKey));
        List<PhotoResponse> photos = parseEmbeddedEntries(html, resourceKey);
        if (photos.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "No photos found in that folder. Share it as 'Anyone with the link' and add image files.");
        }
        return photos;
    }

    static List<PhotoResponse> parseEmbeddedEntries(String html, String resourceKey) {
        List<PhotoResponse> photos = new ArrayList<>();
        if (html == null || html.isBlank()) {
            return photos;
        }
        Matcher entries = ENTRY_PATTERN.matcher(html);
        while (entries.find()) {
            String id = entries.group(1);
            String body = entries.group(2);
            Matcher href = HREF_PATTERN.matcher(body);
            if (!href.find() || !href.group(1).contains("/file/d/" + id + "/")) {
                continue;
            }
            String name = photoName(body);
            String mimeType = photoMime(body, name);
            if (mimeType == null || !mimeType.startsWith("image/")) {
                continue;
            }
            photos.add(new PhotoResponse(
                    id,
                    name,
                    mimeType,
                    thumbUrl(id, 1200, resourceKey),
                    viewUrl(id, 2200, resourceKey),
                    downloadUrl(id, resourceKey),
                    null));
        }
        return photos;
    }

    private static String photoName(String body) {
        Matcher title = TITLE_PATTERN.matcher(body);
        String name = title.find()
                ? HtmlUtils.htmlUnescape(title.group(1).replaceAll("<[^>]+>", ""))
                : "";
        return name.isBlank() ? "photo" : name.trim();
    }

    private static String photoMime(String body, String name) {
        Matcher icon = ICON_TYPE_PATTERN.matcher(body);
        String mimeType = icon.find() ? icon.group(1).trim() : "";
        if (mimeType.isBlank()) {
            mimeType = R2StorageService.mimeFor(name);
        }
        return "application/octet-stream".equals(mimeType) ? null : mimeType;
    }

    private String fetchHtml(String url) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(30))
                    .header("User-Agent", "Mozilla/5.0")
                    .GET()
                    .build();
            HttpResponse<byte[]> response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_GATEWAY,
                        "Google Drive folder is not public or could not be read.");
            }
            return new String(response.body(), StandardCharsets.UTF_8);
        } catch (IOException | InterruptedException error) {
            if (error instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "Could not reach Google Drive: " + error.getMessage());
        }
    }

    private List<PhotoResponse> listViaApi(String folderId) {
        List<PhotoResponse> photos = new ArrayList<>();
        String pageToken = null;
        while (true) {
            String url = buildListUrl(folderId, pageToken);
            HttpResponse<byte[]> response;
            try {
                HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                        .timeout(Duration.ofSeconds(30))
                        .GET()
                        .build();
                response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
            } catch (IOException | InterruptedException error) {
                if (error instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                throw new ResponseStatusException(
                        HttpStatus.BAD_GATEWAY,
                        "Could not reach Google Drive: " + error.getMessage());
            }

            if (response.statusCode() != 200) {
                String body = new String(response.body(), StandardCharsets.UTF_8);
                throw new ResponseStatusException(
                        HttpStatus.BAD_GATEWAY,
                        "Google Drive API " + response.statusCode() + ": "
                                + body.substring(0, Math.min(body.length(), 500)));
            }

            JsonNode root;
            try {
                root = mapper.readTree(response.body());
            } catch (RuntimeException error) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Invalid Google Drive response");
            }

            for (JsonNode file : root.path("files")) {
                String id = file.path("id").asText("");
                String mimeType = file.path("mimeType").asText("");
                if (id.isBlank() || !mimeType.startsWith("image/")) {
                    continue;
                }
                String name = file.path("name").asText("photo");
                Long size = file.hasNonNull("size") ? file.path("size").asLong() : null;
                photos.add(new PhotoResponse(
                        id,
                        name,
                        mimeType,
                        thumbUrl(id, 1200),
                        viewUrl(id, 2200),
                        downloadUrl(id),
                        size));
            }

            pageToken = root.path("nextPageToken").asText(null);
            if (pageToken == null || pageToken.isBlank()) {
                break;
            }
        }
        return photos;
    }

    private String buildListUrl(String folderId, String pageToken) {
        String query = "'" + folderId + "' in parents and trashed=false and mimeType contains 'image/'";
        StringBuilder url = new StringBuilder(DRIVE_FILES)
                .append("?q=").append(encode(query))
                .append("&fields=").append(encode("files(id,name,mimeType,size),nextPageToken"))
                .append("&pageSize=1000")
                .append("&orderBy=").append(encode("name"))
                .append("&supportsAllDrives=true")
                .append("&includeItemsFromAllDrives=true")
                .append("&key=").append(encode(apiKey));
        if (pageToken != null && !pageToken.isBlank()) {
            url.append("&pageToken=").append(encode(pageToken));
        }
        return url.toString();
    }

    private static String cacheKey(String folderId, String resourceKey) {
        return folderId + "|" + (resourceKey == null ? "" : resourceKey);
    }

    private static String keySuffix(String resourceKey) {
        return resourceKey == null || resourceKey.isBlank()
                ? ""
                : "&resourcekey=" + encode(resourceKey);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
