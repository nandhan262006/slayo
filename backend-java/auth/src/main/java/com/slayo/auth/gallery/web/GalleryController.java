package com.slayo.auth.gallery.web;

import com.slayo.auth.gallery.dto.GalleryCreateRequest;
import com.slayo.auth.gallery.dto.GalleryPublicResponse;
import com.slayo.auth.gallery.dto.GalleryResponse;
import com.slayo.auth.gallery.dto.GalleryUpdateRequest;
import com.slayo.auth.gallery.dto.PhotoResponse;
import com.slayo.auth.gallery.dto.PhotosResponse;
import com.slayo.auth.gallery.dto.PhotoUploadTicket;
import com.slayo.auth.gallery.model.Gallery;
import com.slayo.auth.gallery.security.RateLimiter;
import com.slayo.auth.gallery.service.GDriveService;
import com.slayo.auth.gallery.service.GalleryService;
import com.slayo.auth.gallery.service.R2StorageService;
import com.slayo.auth.model.User;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/gallery")
public class GalleryController {

    private static final String ACCESS_COOKIE_PREFIX = "gallery_access_";
    private static final long DAY_SECONDS = 24 * 60 * 60;

    private final GalleryService galleryService;
    private final RateLimiter rateLimiter;
    private final GDriveService gdrive;
    private final R2StorageService r2;
    private final boolean secureCookie;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(20))
            .followRedirects(HttpClient.Redirect.ALWAYS)
            .build();

    public GalleryController(
            GalleryService galleryService,
            RateLimiter rateLimiter,
            GDriveService gdrive,
            R2StorageService r2,
            @Value("${slayo.gallery.secure-cookie:false}") boolean secureCookie) {
        this.galleryService = galleryService;
        this.rateLimiter = rateLimiter;
        this.gdrive = gdrive;
        this.r2 = r2;
        this.secureCookie = secureCookie;
    }

    /* ------------------------------------------------------------------ */
    /* Management — scoped to the signed-in studio                        */
    /* ------------------------------------------------------------------ */

    @GetMapping
    public List<GalleryResponse> list(@AuthenticationPrincipal User user) {
        requireUser(user);
        return galleryService.list(user.getId());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public GalleryResponse create(
            @AuthenticationPrincipal User user,
            @RequestBody GalleryCreateRequest body) {
        requireUser(user);
        return galleryService.create(body, user.getId());
    }

    @PatchMapping("/{slug}")
    public GalleryResponse update(
            @AuthenticationPrincipal User user,
            @PathVariable String slug,
            @RequestBody GalleryUpdateRequest body) {
        requireUser(user);
        return galleryService.update(slug, body, user.getId());
    }

    @DeleteMapping("/{slug}")
    public Map<String, Object> delete(
            @AuthenticationPrincipal User user,
            @PathVariable String slug) {
        requireUser(user);
        if (!galleryService.delete(slug, user.getId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Not found");
        }
        return Map.of("ok", true);
    }

    /** Uploads photos into an R2-backed gallery (multipart fallback path). */
    @PostMapping(value = "/{slug}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public PhotosResponse upload(
            @AuthenticationPrincipal User user,
            @PathVariable String slug,
            @RequestParam("files") List<MultipartFile> files) {
        requireUser(user);
        Gallery gallery = galleryService.requireOwned(slug, user.getId());
        return new PhotosResponse(galleryService.uploadPhotos(gallery, files));
    }

    /** Hands the browser a presigned PUT url for a direct-to-R2 upload. */
    @PostMapping(value = "/{slug}/photos/presign", consumes = MediaType.APPLICATION_JSON_VALUE)
    public PhotoUploadTicket presign(
            @AuthenticationPrincipal User user,
            @PathVariable String slug,
            @RequestBody Map<String, Object> body) {
        requireUser(user);
        Gallery gallery = galleryService.requireOwned(slug, user.getId());
        Object filename = body.get("filename");
        return galleryService.createUploadTicket(
                gallery,
                filename == null ? null : filename.toString(),
                parseSize(body.get("size")));
    }

    private static Long parseSize(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text && !text.isBlank()) {
            try {
                return Long.parseLong(text.trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    /** Registers fresh direct uploads by re-listing R2 and refreshing the cached listing. */
    @PostMapping("/{slug}/photos/confirm")
    public PhotosResponse confirm(
            @AuthenticationPrincipal User user,
            @PathVariable String slug) {
        requireUser(user);
        Gallery gallery = galleryService.requireOwned(slug, user.getId());
        return new PhotosResponse(galleryService.confirmPhotos(gallery));
    }

    /** Deletes one uploaded photo from an R2-backed gallery. */
    @DeleteMapping("/{slug}/photos/{photoId}")
    public Map<String, Object> deletePhoto(
            @AuthenticationPrincipal User user,
            @PathVariable String slug,
            @PathVariable String photoId) {
        requireUser(user);
        galleryService.deletePhoto(slug, photoId, user.getId());
        return Map.of("ok", true);
    }

    /* ------------------------------------------------------------------ */
    /* Public                                                             */
    /* ------------------------------------------------------------------ */

    @GetMapping("/config")
    public Map<String, Object> config() {
        return Map.of("drive", gdrive.configured(), "r2", r2.configured());
    }

    @GetMapping("/{slug}")
    public GalleryPublicResponse publicMeta(@PathVariable String slug) {
        Gallery gallery = galleryService.require(slug, false);
        return galleryService.publicResponse(gallery);
    }

    @GetMapping("/{slug}/photos")
    public PhotosResponse photos(
            @PathVariable String slug,
            @RequestParam(required = false) String code,
            HttpServletRequest request,
            HttpServletResponse response) {
        Gallery gallery = galleryService.require(slug, false);
        String expected = gallery.getPassword();

        if (expected != null && !expected.isBlank()) {
            String cookieCode = cookie(request, ACCESS_COOKIE_PREFIX + slug);
            boolean viaCode = code != null && !code.isEmpty() && constantTimeEquals(code, expected);
            boolean viaCookie = cookieCode != null && !cookieCode.isEmpty() && constantTimeEquals(cookieCode, expected);
            // Count only failed unlock attempts (as in image() below), so
            // successful code/cookie requests never lock a visitor out.
            if (!viaCode && !viaCookie) {
                String rateKey = "gallery:" + slug + ":" + clientIp(request);
                if (!rateLimiter.check(rateKey, 10, 5 * 60 * 1000L)) {
                    throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many attempts. Try again later.");
                }
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Locked");
            }
            if (viaCode) {
                writeCookie(response, ACCESS_COOKIE_PREFIX + slug, code, (int) (7 * DAY_SECONDS));
            }
        }

        return new PhotosResponse(galleryService.photos(gallery));
    }

    @GetMapping("/{slug}/image/{id}")
    public ResponseEntity<byte[]> image(
            @PathVariable String slug,
            @PathVariable String id,
            @RequestParam(defaultValue = "full") String size,
            @RequestParam(required = false) String dl,
            @RequestParam(required = false) String code,
            HttpServletRequest request) {
        Gallery gallery = galleryService.require(slug, false);
        String expected = gallery.getPassword();

        if (expected != null && !expected.isBlank()) {
            String cookieCode = cookie(request, ACCESS_COOKIE_PREFIX + slug);
            boolean viaCode = code != null && !code.isEmpty() && constantTimeEquals(code, expected);
            boolean viaCookie = cookieCode != null && !cookieCode.isEmpty() && constantTimeEquals(cookieCode, expected);
            if (!viaCode && !viaCookie) {
                String rateKey = "img:" + slug + ":" + clientIp(request);
                if (!rateLimiter.check(rateKey, 30, 5 * 60 * 1000L)) {
                    throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many attempts");
                }
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Forbidden");
            }
        }

        List<PhotoResponse> photos = galleryService.photos(gallery);
        PhotoResponse photo = photos.stream()
                .filter((p) -> p.id().equals(id))
                .findFirst()
                .orElse(null);
        if (photo == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Not found");
        }

        boolean asDownload = "1".equals(dl);
        byte[] bytes;
        MediaType contentType = mediaType(photo.mimeType());
        if ("r2".equals(gallery.getStorage())) {
            if (id == null || id.isBlank() || id.contains("/") || id.contains("..")) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Not found");
            }
            bytes = r2.get(R2StorageService.key(slug, id));
            if (!asDownload && "thumb".equals(size)) {
                byte[] resized = thumbnail(bytes, 800);
                if (resized != null) {
                    bytes = resized;
                    contentType = MediaType.IMAGE_JPEG;
                }
            }
        } else {
            GDriveService.FolderLink link = GDriveService.parseFolderLink(gallery.getDriveUrl());
            String resourceKey = link == null ? null : link.resourceKey();
            String source = asDownload
                    ? GDriveService.downloadUrl(id, resourceKey)
                    : "thumb".equals(size)
                            ? GDriveService.thumbUrl(id, 800, resourceKey)
                            : GDriveService.viewUrl(id, 1600, resourceKey);
            bytes = fetchDrive(source);
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(contentType);
        // Password-protected bytes must never land in a shared cache under
        // this codeless URL; only open galleries get public caching.
        boolean passwordProtected = expected != null && !expected.isBlank();
        headers.setCacheControl(passwordProtected
                ? "private, no-store"
                : "thumb".equals(size)
                        ? "public, max-age=604800, s-maxage=604800, stale-while-revalidate=2592000"
                        : "public, max-age=86400, s-maxage=86400, stale-while-revalidate=604800");
        headers.set("Referrer-Policy", "no-referrer");
        headers.set("X-Content-Type-Options", "nosniff");
        headers.set(HttpHeaders.CONTENT_DISPOSITION, asDownload ? "attachment" : "inline");
        return new ResponseEntity<>(bytes, headers, HttpStatus.OK);
    }

    /* ------------------------------------------------------------------ */
    /* Helpers                                                            */
    /* ------------------------------------------------------------------ */

    private static void requireUser(User user) {
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not authenticated");
        }
    }

    private byte[] fetchDrive(String url) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(30))
                    .GET()
                    .build();
            HttpResponse<byte[]> response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_GATEWAY,
                        "Upstream error " + response.statusCode());
            }
            return response.body();
        } catch (IOException | InterruptedException error) {
            if (error instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Could not load image");
        }
    }

    /**
     * Downscales an R2 photo for thumbnail requests. Returns null when the image
     * cannot be read or is already small enough, so the caller keeps the original.
     */
    private static byte[] thumbnail(byte[] bytes, int maxWidth) {
        try {
            BufferedImage source = ImageIO.read(new ByteArrayInputStream(bytes));
            if (source == null || source.getWidth() <= maxWidth) {
                return null;
            }
            int width = maxWidth;
            int height = Math.max(1, (int) Math.round(source.getHeight() * (maxWidth / (double) source.getWidth())));
            BufferedImage target = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics = target.createGraphics();
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(source, 0, 0, width, height, null);
            graphics.dispose();
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            return ImageIO.write(target, "jpg", output) ? output.toByteArray() : null;
        } catch (IOException | RuntimeException error) {
            return null;
        }
    }

    private static MediaType mediaType(String mime) {
        if (mime != null && mime.startsWith("image/")) {
            try {
                return MediaType.parseMediaType(mime);
            } catch (RuntimeException ignored) {
                // fall through
            }
        }
        return MediaType.IMAGE_JPEG;
    }

    private static String cookie(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (name.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private void writeCookie(HttpServletResponse response, String name, String value, int maxAgeSeconds) {
        ResponseCookie cookie = ResponseCookie.from(name, value)
                .httpOnly(true)
                .sameSite("Lax")
                .path("/")
                .maxAge(maxAgeSeconds)
                .secure(secureCookie)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private static boolean constantTimeEquals(String a, String b) {
        byte[] left = (a == null ? "" : a).getBytes(StandardCharsets.UTF_8);
        byte[] right = (b == null ? "" : b).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(left, right);
    }

    private static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("x-forwarded-for");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr() == null ? "unknown" : request.getRemoteAddr();
    }
}
