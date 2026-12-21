package com.slayo.gateway.web;

import com.slayo.gateway.security.JwtService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@RestController
public class ProxyController {

    private static final Set<String> HOP_BY_HOP = Set.of(
            "host", "content-length", "connection", "transfer-encoding"
    );

    private static final Set<String> PUBLIC_PATHS = Set.of(
            "/auth/register",
            "/auth/login",
            "/auth/otp/request",
            "/auth/otp/verify",
            "/auth/google/login",
            "/auth/google/callback",
            "/auth/google/status",
            "/health"
    );

    /** Public gallery reads: config, metadata, photo list, and proxied images. */
    private static final Pattern PUBLIC_GALLERY_GET =
            Pattern.compile("^/gallery/[^/]+(?:/(?:photos|image/.*))?$");

    /** Public event gallery reads: metadata, paginated photos, and images. */
    private static final Pattern PUBLIC_EVENTS_GET =
            Pattern.compile("^/events/public/[^/]+(?:/(?:photos|image/.*))?$");

    private final JwtService jwtService;
    private final Map<String, String> routes;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(30))
            .build();

    public ProxyController(
            JwtService jwtService,
            @Value("${slayo.services.auth-url}") String authUrl,
            @Value("${slayo.services.events-url}") String eventsUrl,
            @Value("${slayo.services.gallery-url:${slayo.services.auth-url}}") String galleryUrl) {
        this.jwtService = jwtService;
        this.routes = Map.of("/auth", authUrl, "/events", eventsUrl, "/gallery", galleryUrl);
    }

    private static boolean isPublic(String method, String path) {
        if (PUBLIC_PATHS.contains(path)) {
            return true;
        }
        return "GET".equalsIgnoreCase(method)
                && (PUBLIC_GALLERY_GET.matcher(path).matches()
                        || PUBLIC_EVENTS_GET.matcher(path).matches());
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "ok", "service", "gateway");
    }

    @RequestMapping(
            value = "/**",
            method = {RequestMethod.GET, RequestMethod.POST, RequestMethod.PUT,
                    RequestMethod.PATCH, RequestMethod.DELETE}
    )
    public ResponseEntity<byte[]> forward(HttpServletRequest request) throws Exception {
        String fullPath = request.getRequestURI();
        byte[] body = request.getInputStream().readAllBytes();

        Map<String, String> headers = new LinkedHashMap<>();
        var names = request.getHeaderNames();
        while (names.hasMoreElements()) {
            String name = names.nextElement();
            if (!HOP_BY_HOP.contains(name.toLowerCase())) {
                headers.put(name, request.getHeader(name));
            }
        }

        // 1. Auth gate: everything not public must carry a valid JWT.
        if (!isPublic(request.getMethod(), fullPath)) {
            String authorization = request.getHeader("Authorization");
            String token = (authorization != null
                    && authorization.regionMatches(true, 0, "Bearer ", 0, 7))
                    ? authorization.substring(7).trim()
                    : null;

            if (token == null) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not authenticated");
            }
            try {
                headers.put("x-gateway-user", jwtService.parse(token).getSubject());
            } catch (RuntimeException invalid) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid token");
            }
        }

        // 2. Find which internal service owns this prefix.
        String target = null;
        for (var route : routes.entrySet()) {
            if (fullPath.startsWith(route.getKey())) {
                target = route.getValue();
                break;
            }
        }
        if (target == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No route for " + fullPath);
        }

        String upstreamUrl = target + fullPath;
        if (request.getQueryString() != null) {
            upstreamUrl += "?" + request.getQueryString();
        }

        // 3. Pure proxy: forward method, headers, and body.
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(upstreamUrl))
                .timeout(Duration.ofSeconds(30))
                .method(request.getMethod(), body.length == 0
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofByteArray(body));

        headers.forEach((name, value) -> {
            try {
                builder.header(name, value);
            } catch (IllegalArgumentException restrictedHeader) {
                // HttpClient forbids setting some headers (e.g. Expect); ignore them.
            }
        });

        HttpResponse<byte[]> upstream;
        try {
            upstream = http.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
        } catch (java.io.IOException | InterruptedException unreachable) {
            String reason = unreachable.getMessage() == null
                    ? unreachable.getClass().getSimpleName()
                    : unreachable.getMessage();
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "Service unreachable: " + reason
            );
        }

        HttpHeaders responseHeaders = new HttpHeaders();
        upstream.headers().map().forEach((name, values) -> {
            if (!HOP_BY_HOP.contains(name.toLowerCase())) {
                responseHeaders.put(name, new ArrayList<>(values));
            }
        });

        return ResponseEntity.status(upstream.statusCode())
                .headers(responseHeaders)
                .body(upstream.body());
    }
}
