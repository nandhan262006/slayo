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
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.model.CORSConfiguration;
import software.amazon.awssdk.services.s3.model.CORSRule;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.PutBucketCorsRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Object;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Cloudflare R2 (S3-compatible) storage for gallery photos.
 * Objects live under {@code galleries/<slug>/<id>} where {@code id} is
 * {@code <uuid>-<safe-filename>} so it is safe as a single path segment.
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

    /** Everything the browser needs for one direct upload. */
    public record UploadTicket(String id, String url, Instant expiresAt) {
    }

    private final S3Client s3;
    private final S3Presigner presigner;
    private final String bucket;

    public R2StorageService(
            @Value("${slayo.r2.endpoint:}") String endpoint,
            @Value("${slayo.r2.bucket:slayo}") String bucket,
            @Value("${slayo.r2.access-key:}") String accessKey,
            @Value("${slayo.r2.secret-key:}") String secretKey) {
        this.bucket = bucket == null ? "" : bucket.trim();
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
     * Creates a short-lived presigned PUT url so the browser can upload the
     * file straight to R2 — the server never proxies the bytes.
     */
    public UploadTicket presignUpload(String slug, String filename) {
        requireConfigured();
        String id = UUID.randomUUID() + "-" + sanitize(filename);
        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(bucket)
                .key(key(slug, id))
                .build();
        PresignedPutObjectRequest presigned = presigner.presignPutObject(builder -> builder
                .putObjectRequest(request)
                .signatureDuration(PRESIGN_TTL));
        Instant expires = presigned.expiration() != null
                ? presigned.expiration()
                : Instant.now().plus(PRESIGN_TTL);
        return new UploadTicket(id, presigned.url().toString(), expires);
    }

    public Instant presignTtlEnds() {
        return Instant.now().plus(PRESIGN_TTL);
    }

    /**
     * Installs the CORS rules browsers need for presigned PUTs (idempotent).
     * Best-effort: R2 rejects unsupported config shapes, so failures just log.
     */
    public void ensureCors() {
        if (s3 == null) {
            return;
        }
        try {
            s3.putBucketCors(PutBucketCorsRequest.builder()
                    .bucket(bucket)
                    .corsConfiguration(CORSConfiguration.builder()
                            .corsRules(CORSRule.builder()
                                    .allowedOrigins("*")
                                    .allowedMethods("PUT", "GET", "HEAD")
                                    .allowedHeaders("*")
                                    .exposeHeaders("ETag")
                                    .maxAgeSeconds(3600)
                                    .build())
                            .build())
                    .build());
        } catch (RuntimeException error) {
            // Handled at the call site so startup never breaks over CORS.
            throw error;
        }
    }

    /** Uploads one photo and returns its stable id ({@code <uuid>-<safe-name>}). */
    public String putPhoto(String slug, String filename, byte[] bytes, String contentType) {
        requireConfigured();
        String id = UUID.randomUUID() + "-" + sanitize(filename);
        s3.putObject(
                builder -> builder.bucket(bucket).key(key(slug, id)).contentType(contentType),
                RequestBody.fromBytes(bytes));
        return id;
    }

    public byte[] get(String key) {
        return getObject(key);
    }

    public void delete(String key) {
        requireConfigured();
        s3.deleteObject(builder -> builder.bucket(bucket).key(key));
    }

    /** Deletes every object stored for one gallery. No-op when R2 is not configured. */
    public void deleteGallery(String slug) {
        deletePrefix(key(slug, ""));
    }

    /** Deletes every object under one prefix. No-op when R2 is not configured. */
    public void deletePrefix(String prefix) {
        if (s3 == null) {
            return;
        }
        String token = null;
        do {
            ListObjectsV2Request.Builder request = ListObjectsV2Request.builder()
                    .bucket(bucket)
                    .prefix(prefix);
            if (token != null) {
                request.continuationToken(token);
            }
            ListObjectsV2Response page = s3.listObjectsV2(request.build());
            for (S3Object object : page.contents()) {
                if (!object.key().endsWith("/")) {
                    s3.deleteObject(builder -> builder.bucket(bucket).key(object.key()));
                }
            }
            token = page.isTruncated() ? page.nextContinuationToken() : null;
        } while (token != null);
    }

    /** Stores arbitrary bytes under one explicit key (used by event galleries). */
    public String putObject(String key, byte[] bytes, String contentType) {
        requireConfigured();
        s3.putObject(
                builder -> builder.bucket(bucket).key(key).contentType(contentType),
                RequestBody.fromBytes(bytes));
        return key;
    }

    /** Reads arbitrary bytes from one explicit key (used by event galleries). */
    public byte[] getObject(String key) {
        requireConfigured();
        ResponseBytes<GetObjectResponse> response = s3.getObjectAsBytes(GetObjectRequest.builder()
                .bucket(bucket)
                .key(key)
                .build());
        return response.asByteArray();
    }

    /** Lists the photos stored under {@code galleries/<slug>/}. */
    public List<PhotoResponse> listPhotos(String slug) {
        requireConfigured();
        String prefix = key(slug, "");
        List<PhotoResponse> photos = new ArrayList<>();
        String token = null;
        do {
            ListObjectsV2Request.Builder request = ListObjectsV2Request.builder()
                    .bucket(bucket)
                    .prefix(prefix);
            if (token != null) {
                request.continuationToken(token);
            }
            ListObjectsV2Response page = s3.listObjectsV2(request.build());
            for (S3Object object : page.contents()) {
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
                        id,
                        name,
                        mimeFor(name),
                        proxyUrl(slug, id, "thumb"),
                        proxyUrl(slug, id, "full"),
                        proxyUrl(slug, id, null),
                        object.size()));
            }
            token = page.isTruncated() ? page.nextContinuationToken() : null;
        } while (token != null);
        return photos;
    }

    private void requireConfigured() {
        if (s3 == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "R2 storage is not configured. Set R2_ENDPOINT, R2_BUCKET, R2_ACCESS_KEY_ID and R2_SECRET_ACCESS_KEY.");
        }
    }

    public static String key(String slug, String id) {
        return "galleries/" + slug + "/" + id;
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

    static String mimeFor(String filename) {
        String name = filename.toLowerCase();
        int dot = name.lastIndexOf('.');
        String ext = dot < 0 ? "" : name.substring(dot + 1);
        return MIME_BY_EXT.getOrDefault(ext, "application/octet-stream");
    }

    private static String proxyUrl(String slug, String id, String size) {
        // The browser reaches the backend through the Next.js /api/gallery rewrite.
        StringBuilder url = new StringBuilder("/api/gallery/")
                .append(encode(slug))
                .append("/image/")
                .append(encode(id));
        if (size != null) {
            url.append("?size=").append(size);
        }
        return url.toString();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
