package com.slayo.auth.gallery.service;

import com.slayo.auth.gallery.dto.PhotoResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.CORSConfiguration;
import software.amazon.awssdk.services.s3.model.CORSRule;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.PutBucketCorsRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Object;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Cloudflare R2 (S3-compatible) storage. All objects live in a per-studio
 * tree (see {@link R2Keys}); the bucket is private and every read is handed
 * out as a short-lived presigned GET url only after the caller has passed the
 * access checks.
 */
@Service
public class R2StorageService {

    private static final Pattern UUID_NAME = Pattern.compile(
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}-(.+)");
    private static final Map<String, String> MIME_BY_EXT = Map.ofEntries(
            Map.entry("jpg", "image/jpeg"),
            Map.entry("jpeg", "image/jpeg"),
            Map.entry("png", "image/png"),
            Map.entry("webp", "image/webp"),
            Map.entry("gif", "image/gif"),
            Map.entry("avif", "image/avif"),
            Map.entry("heic", "image/heic"),
            Map.entry("heif", "image/heif"),
            Map.entry("bmp", "image/bmp"),
            Map.entry("tif", "image/tiff"),
            Map.entry("tiff", "image/tiff"));

    private static final Duration PRESIGN_TTL = Duration.ofMinutes(15);
    private static final int THUMB_WIDTH = 800;
    private static final int VIEW_WIDTH = 1600;

    /** Everything the browser needs for one direct upload. */
    public record UploadTicket(String id, String url, String contentType, Instant expiresAt) {
    }

    private final S3Client s3;
    private final S3Presigner presigner;
    private final String bucket;
    private final List<String> allowedOrigins;

    public R2StorageService(
            @Value("${slayo.r2.endpoint:}") String endpoint,
            @Value("${slayo.r2.bucket:slayo}") String bucket,
            @Value("${slayo.r2.access-key:}") String accessKey,
            @Value("${slayo.r2.secret-key:}") String secretKey,
            @Value("${slayo.r2.allowed-origins:http://localhost:3000}") String allowedOrigins) {
        this.bucket = bucket == null ? "" : bucket.trim();
        this.allowedOrigins = parseOrigins(allowedOrigins);
        boolean ready = endpoint != null && !endpoint.isBlank()
                && !this.bucket.isBlank()
                && accessKey != null && !accessKey.isBlank()
                && secretKey != null && !secretKey.isBlank();
        if (ready) {
            URI base = URI.create(endpoint.trim());
            StaticCredentialsProvider credentials = StaticCredentialsProvider.create(
                    AwsBasicCredentials.create(accessKey.trim(), secretKey.trim()));
            S3Configuration pathStyle = S3Configuration.builder()
                    .pathStyleAccessEnabled(true)
                    .build();
            this.s3 = S3Client.builder()
                    .endpointOverride(base)
                    .region(Region.of("auto"))
                    .credentialsProvider(credentials)
                    .serviceConfiguration(pathStyle)
                    .build();
            this.presigner = S3Presigner.builder()
                    .endpointOverride(base)
                    .region(Region.of("auto"))
                    .credentialsProvider(credentials)
                    .serviceConfiguration(pathStyle)
                    .build();
        } else {
            this.s3 = null;
            this.presigner = null;
        }
    }

    public boolean configured() {
        return s3 != null;
    }

    /**
     * Creates a short-lived presigned PUT url scoped to the studio's gallery
     * prefix. Content-Type and Content-Length are bound into the signature so
     * the browser can only upload the exact type and size that was validated.
     */
    public UploadTicket presignUpload(
            long studioId, String slug, String filename, String contentType, long sizeBytes) {
        requireConfigured();
        if (contentType == null || !contentType.startsWith("image/")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only image files can be uploaded.");
        }
        if (sizeBytes <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "File size is required.");
        }
        String id = UUID.randomUUID() + "-" + sanitize(filename);
        String key = R2Keys.galleryOriginal(studioId, slug, id);
        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(bucket)
                .key(key)
                .contentType(contentType)
                .contentLength(sizeBytes)
                .build();
        PresignedPutObjectRequest presigned = presigner.presignPutObject(builder -> builder
                .putObjectRequest(request)
                .signatureDuration(PRESIGN_TTL));
        Instant expires = presigned.expiration() != null
                ? presigned.expiration()
                : Instant.now().plus(PRESIGN_TTL);
        return new UploadTicket(id, presigned.url().toString(), contentType, expires);
    }

    /** Short-lived presigned GET url for one object in the private bucket. */
    public String presignGet(String key) {
        requireConfigured();
        GetObjectRequest request = GetObjectRequest.builder()
                .bucket(bucket)
                .key(key)
                .build();
        PresignedGetObjectRequest presigned = presigner.presignGetObject(builder -> builder
                .getObjectRequest(request)
                .signatureDuration(PRESIGN_TTL));
        return presigned.url().toString();
    }

    /** Presigned GET that downloads the object with its original filename. */
    public String presignDownload(String key, String filename) {
        requireConfigured();
        String name = displayFilename(filename);
        String disposition = "attachment; filename=\"" + name + "\"; filename*=UTF-8''"
                + URLEncoder.encode(name, StandardCharsets.UTF_8).replace("+", "%20");
        GetObjectRequest request = GetObjectRequest.builder()
                .bucket(bucket)
                .key(key)
                .responseContentDisposition(disposition)
                .build();
        PresignedGetObjectRequest presigned = presigner.presignGetObject(builder -> builder
                .getObjectRequest(request)
                .signatureDuration(PRESIGN_TTL));
        return presigned.url().toString();
    }

    /**
     * Installs the CORS rules browsers need for presigned PUTs (idempotent).
     * Only the configured frontend origins are allowed. Best-effort: failures
     * are logged by the warmup component instead of crashing startup.
     */
    public void ensureCors() {
        if (s3 == null) {
            return;
        }
        s3.putBucketCors(PutBucketCorsRequest.builder()
                .bucket(bucket)
                .corsConfiguration(CORSConfiguration.builder()
                        .corsRules(CORSRule.builder()
                                .allowedOrigins(allowedOrigins)
                                .allowedMethods("PUT", "GET", "HEAD")
                                .allowedHeaders("Content-Type", "Content-Length", "Range")
                                .exposeHeaders("ETag")
                                .maxAgeSeconds(3600)
                                .build())
                        .build())
                .build());
    }

    /** Uploads a gallery photo as original + thumb + view and returns its id. */
    public String putGalleryPhoto(
            long studioId, String slug, String filename, byte[] bytes, String contentType) {
        requireConfigured();
        String id = UUID.randomUUID() + "-" + sanitize(filename);
        putObject(R2Keys.galleryOriginal(studioId, slug, id), bytes, contentType);
        putDerivatives(
                R2Keys.galleryThumb(studioId, slug, id),
                R2Keys.galleryView(studioId, slug, id),
                bytes,
                contentType);
        return id;
    }

    /** Uploads an event photo as original + thumb + view; returns the original key. */
    public String storeEventPhoto(
            long studioId, String slug, String driveFileId, byte[] bytes, String contentType) {
        requireConfigured();
        String key = R2Keys.eventOriginal(studioId, slug, driveFileId);
        putObject(key, bytes, contentType);
        putDerivatives(
                R2Keys.eventThumb(studioId, slug, driveFileId),
                R2Keys.eventView(studioId, slug, driveFileId),
                bytes,
                contentType);
        return key;
    }

    /** Lists a gallery's originals with fresh presigned GET urls. */
    public List<PhotoResponse> listGalleryPhotos(long studioId, String slug) {
        return signGalleryPhotos(studioId, slug, listGalleryPhotoMetadata(studioId, slug));
    }

    /** Lists a gallery's originals as metadata only (safe to persist in the DB). */
    public List<PhotoResponse> listGalleryPhotoMetadata(long studioId, String slug) {
        requireConfigured();
        String prefix = R2Keys.galleryOriginalsPrefix(studioId, slug);
        List<PhotoResponse> photos = new ArrayList<>();
        for (S3Object object : listObjects(prefix)) {
            String objectKey = object.key();
            if (objectKey.equals(prefix) || objectKey.endsWith("/")) {
                continue;
            }
            String id = objectKey.substring(prefix.length());
            String name = displayName(id);
            if (id.isBlank() || name.isBlank()) {
                continue;
            }
            photos.add(new PhotoResponse(
                    id, name, mimeFor(name), "", "", "", object.size()));
        }
        return photos;
    }

    /** Re-signs stored photo metadata into fresh presigned GET urls. */
    public List<PhotoResponse> signGalleryPhotos(
            long studioId, String slug, List<PhotoResponse> records) {
        requireConfigured();
        List<PhotoResponse> signed = new ArrayList<>();
        if (records == null) {
            return signed;
        }
        for (PhotoResponse photo : records) {
            if (photo == null || photo.id() == null || photo.id().isBlank()) {
                continue;
            }
            String name = photo.name() == null || photo.name().isBlank()
                    ? displayName(photo.id())
                    : photo.name();
            String mime = photo.mimeType() != null && photo.mimeType().startsWith("image/")
                    ? photo.mimeType()
                    : mimeFor(name);
            signed.add(new PhotoResponse(
                    photo.id(),
                    name,
                    mime,
                    presignGet(R2Keys.galleryThumb(studioId, slug, photo.id())),
                    presignGet(R2Keys.galleryView(studioId, slug, photo.id())),
                    presignDownload(R2Keys.galleryOriginal(studioId, slug, photo.id()), name),
                    photo.size()));
        }
        return signed;
    }

    /**
     * Validates direct uploads after the browser finishes PUTting to R2:
     * removes oversized or non-image objects and generates missing derivative
     * thumbnails for the rest. Throws 400 when any object was rejected.
     */
    public void confirmGalleryUploads(long studioId, String slug, long maxBytes) {
        requireConfigured();
        String originalsPrefix = R2Keys.galleryOriginalsPrefix(studioId, slug);
        String thumbsPrefix = R2Keys.galleryPrefix(studioId, slug) + "thumbs/";
        String viewsPrefix = R2Keys.galleryPrefix(studioId, slug) + "views/";

        Set<String> derivatives = new HashSet<>();
        for (S3Object object : listObjects(thumbsPrefix)) {
            derivatives.add(object.key());
        }
        for (S3Object object : listObjects(viewsPrefix)) {
            derivatives.add(object.key());
        }

        boolean rejected = false;
        for (S3Object object : listObjects(originalsPrefix)) {
            String key = object.key();
            if (key.equals(originalsPrefix) || key.endsWith("/")) {
                continue;
            }
            String id = key.substring(originalsPrefix.length());
            long size = object.size() == null ? -1L : object.size();
            if (size <= 0 || (maxBytes > 0 && size > maxBytes)) {
                deleteGalleryPhoto(studioId, slug, id);
                rejected = true;
                continue;
            }
            String thumbKey = thumbsPrefix + id;
            String viewKey = viewsPrefix + id;
            if (derivatives.contains(thumbKey) && derivatives.contains(viewKey)) {
                continue;
            }
            byte[] bytes = getObject(key);
            if (!looksLikeImage(bytes)) {
                deleteGalleryPhoto(studioId, slug, id);
                rejected = true;
                continue;
            }
            putDerivatives(thumbKey, viewKey, bytes, mimeFor(displayName(id)));
        }
        if (rejected) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Some files were rejected because they were larger than 25 MB or were not valid images, and were removed.");
        }
    }

    public void deleteGalleryPhoto(long studioId, String slug, String photoId) {
        requireConfigured();
        delete(R2Keys.galleryOriginal(studioId, slug, photoId));
        delete(R2Keys.galleryThumb(studioId, slug, photoId));
        delete(R2Keys.galleryView(studioId, slug, photoId));
    }

    public void deleteGallery(long studioId, String slug) {
        deletePrefix(R2Keys.galleryPrefix(studioId, slug));
    }

    public void deleteEventPhoto(long studioId, String slug, String driveFileId) {
        requireConfigured();
        delete(R2Keys.eventOriginal(studioId, slug, driveFileId));
        delete(R2Keys.eventThumb(studioId, slug, driveFileId));
        delete(R2Keys.eventView(studioId, slug, driveFileId));
    }

    public void deleteEvent(long studioId, String slug) {
        deletePrefix(R2Keys.eventPrefix(studioId, slug));
    }

    /** Deletes every object under one prefix. No-op when R2 is not configured. */
    public void deletePrefix(String prefix) {
        if (s3 == null) {
            return;
        }
        for (S3Object object : listObjects(prefix)) {
            if (!object.key().endsWith("/")) {
                s3.deleteObject(builder -> builder.bucket(bucket).key(object.key()));
            }
        }
    }

    public void delete(String key) {
        requireConfigured();
        s3.deleteObject(builder -> builder.bucket(bucket).key(key));
    }

    /** Stores arbitrary bytes under one explicit key (original event photos). */
    public String putObject(String key, byte[] bytes, String contentType) {
        requireConfigured();
        s3.putObject(
                builder -> builder.bucket(bucket).key(key).contentType(contentType),
                RequestBody.fromBytes(bytes));
        return key;
    }

    /** Reads arbitrary bytes from one explicit key. */
    public byte[] getObject(String key) {
        requireConfigured();
        ResponseBytes<GetObjectResponse> response = s3.getObjectAsBytes(GetObjectRequest.builder()
                .bucket(bucket)
                .key(key)
                .build());
        return response.asByteArray();
    }

    public byte[] get(String key) {
        return getObject(key);
    }

    private List<S3Object> listObjects(String prefix) {
        List<S3Object> objects = new ArrayList<>();
        String token = null;
        do {
            ListObjectsV2Request.Builder request = ListObjectsV2Request.builder()
                    .bucket(bucket)
                    .prefix(prefix);
            if (token != null) {
                request.continuationToken(token);
            }
            ListObjectsV2Response page = s3.listObjectsV2(request.build());
            objects.addAll(page.contents());
            token = page.isTruncated() ? page.nextContinuationToken() : null;
        } while (token != null);
        return objects;
    }

    private void putDerivatives(
            String thumbKey, String viewKey, byte[] original, String contentType) {
        byte[] thumb = resized(original, THUMB_WIDTH);
        byte[] view = resized(original, VIEW_WIDTH);
        putObject(thumbKey, thumb == null ? original : thumb,
                thumb == null ? contentType : "image/jpeg");
        putObject(viewKey, view == null ? original : view,
                view == null ? contentType : "image/jpeg");
    }

    /** Downscales to maxWidth jpeg; null means "keep the original bytes". */
    static byte[] resized(byte[] bytes, int maxWidth) {
        try {
            BufferedImage source = ImageIO.read(new ByteArrayInputStream(bytes));
            if (source == null || source.getWidth() <= maxWidth) {
                return null;
            }
            int width = maxWidth;
            int height = Math.max(1,
                    (int) Math.round(source.getHeight() * (maxWidth / (double) source.getWidth())));
            BufferedImage target = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics = target.createGraphics();
            graphics.setRenderingHint(
                    RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(source, 0, 0, width, height, null);
            graphics.dispose();
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            return ImageIO.write(target, "jpg", output) ? output.toByteArray() : null;
        } catch (IOException | RuntimeException error) {
            return null;
        }
    }

    /** Cheap signature check so HTML/SVG/random bytes can never pass as images. */
    static boolean looksLikeImage(byte[] bytes) {
        if (bytes == null || bytes.length < 12) {
            return false;
        }
        if ((bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF) {
            return true;
        }
        if ((bytes[0] & 0xFF) == 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G') {
            return true;
        }
        if (bytes[0] == 'G' && bytes[1] == 'I' && bytes[2] == 'F') {
            return true;
        }
        if (bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return true;
        }
        if (bytes[0] == 'B' && bytes[1] == 'M') {
            return true;
        }
        if ((bytes[0] == 'I' && bytes[1] == 'I' && bytes[2] == 42 && bytes[3] == 0)
                || (bytes[0] == 'M' && bytes[1] == 'M' && bytes[2] == 0 && bytes[3] == 42)) {
            return true;
        }
        return bytes[4] == 'f' && bytes[5] == 't' && bytes[6] == 'y' && bytes[7] == 'p';
    }

    private void requireConfigured() {
        if (s3 == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "R2 storage is not configured. Set R2_ENDPOINT, R2_BUCKET, R2_ACCESS_KEY_ID and R2_SECRET_ACCESS_KEY.");
        }
    }

    private static List<String> parseOrigins(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of("http://localhost:3000");
        }
        List<String> origins = Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter((origin) -> !origin.isBlank())
                .distinct()
                .toList();
        return origins.isEmpty() ? List.of("http://localhost:3000") : origins;
    }

    /** Recovers the human filename from {@code <uuid>-<safe-name>}; falls back to the id. */
    static String displayName(String id) {
        var match = UUID_NAME.matcher(id);
        return match.matches() ? match.group(1) : id;
    }

    /** Replaces anything unsafe for a single URL path segment with a dash. */
    static String sanitize(String filename) {
        String cleaned = (filename == null ? "" : filename)
                .replaceAll("[/\\\\?%*:|\"<>#\\s]+", "-")
                .replaceAll("-+", "-")
                .replaceAll("\\.{2,}", ".")
                .replaceAll("^-+|-+$", "");
        return cleaned.isBlank() ? "photo" : cleaned;
    }

    private static String displayFilename(String filename) {
        String cleaned = (filename == null ? "" : filename)
                .replaceAll("[\\r\\n\"\\\\/]+", "-")
                .trim();
        return cleaned.isBlank() ? "photo" : cleaned;
    }

    static String mimeFor(String filename) {
        String name = filename.toLowerCase();
        int dot = name.lastIndexOf('.');
        String ext = dot < 0 ? "" : name.substring(dot + 1);
        return MIME_BY_EXT.getOrDefault(ext, "application/octet-stream");
    }
}
