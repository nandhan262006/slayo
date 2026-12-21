package com.slayo.auth.events.service;

import com.slayo.auth.events.model.GoogleDriveConnection;
import com.slayo.auth.events.repository.GoogleDriveConnectionRepository;
import com.slayo.auth.security.JwtService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Optional Google Drive OAuth for private folders. Slayo uses its own Google
 * Cloud client; studio owners only click "Connect Google Drive".
 */
@Service
public class DriveOAuthService {

    private static final String AUTH_ENDPOINT = "https://accounts.google.com/o/oauth2/v2/auth";
    private static final String TOKEN_ENDPOINT = "https://oauth2.googleapis.com/token";
    private static final String DRIVE_SCOPE = "https://www.googleapis.com/auth/drive.readonly";

    private record CachedToken(String value, long expiresAt) {
    }

    private final RestClient http = RestClient.create();
    private final GoogleDriveConnectionRepository connections;
    private final JwtService jwtService;
    private final TokenCrypto crypto;
    private final String clientId;
    private final String clientSecret;
    private final String redirectUri;
    private final String frontendUrl;
    private final Map<Long, CachedToken> tokens = new ConcurrentHashMap<>();

    public DriveOAuthService(
            GoogleDriveConnectionRepository connections,
            JwtService jwtService,
            TokenCrypto crypto,
            @Value("${slayo.google.client-id}") String clientId,
            @Value("${slayo.google.client-secret}") String clientSecret,
            @Value("${slayo.google.redirect-uri}") String redirectUri,
            @Value("${slayo.frontend-url}") String frontendUrl) {
        this.connections = connections;
        this.jwtService = jwtService;
        this.crypto = crypto;
        this.clientId = clientId == null ? "" : clientId.trim();
        this.clientSecret = clientSecret == null ? "" : clientSecret.trim();
        this.redirectUri = redirectUri;
        this.frontendUrl = frontendUrl;
    }

    public boolean configured() {
        return !clientId.isBlank() && !clientSecret.isBlank();
    }

    @Transactional(readOnly = true)
    public boolean connected(Long ownerId) {
        return ownerId != null && connections.findByOwnerId(ownerId).isPresent();
    }

    public String consentUrl(Long ownerId) {
        if (!configured()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Google Drive connection is not enabled on this server yet.");
        }
        return UriComponentsBuilder.fromUriString(AUTH_ENDPOINT)
                .queryParam("client_id", clientId)
                .queryParam("redirect_uri", redirectUri)
                .queryParam("response_type", "code")
                .queryParam("scope", DRIVE_SCOPE)
                .queryParam("access_type", "offline")
                .queryParam("prompt", "consent")
                .queryParam("state", jwtService.createDriveState(ownerId))
                .build()
                .toUriString();
    }

    @Transactional
    public void handleCallback(Long ownerId, String code) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("code", code);
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        form.add("redirect_uri", redirectUri);
        form.add("grant_type", "authorization_code");

        Map<?, ?> body = http.post()
                .uri(TOKEN_ENDPOINT)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(Map.class);

        Object refresh = body == null ? null : body.get("refresh_token");
        if (refresh == null || refresh.toString().isBlank()) {
            throw new IllegalStateException("Google did not return a refresh token");
        }

        GoogleDriveConnection connection = connections.findByOwnerId(ownerId)
                .orElseGet(() -> {
                    GoogleDriveConnection created = new GoogleDriveConnection();
                    created.setOwnerId(ownerId);
                    return created;
                });
        connection.setRefreshToken(crypto.encrypt(refresh.toString()));
        connections.save(connection);
        tokens.remove(ownerId);
    }

    /** Returns a short-lived Drive access token for this studio, refreshing when needed. */
    @Transactional(readOnly = true)
    public String accessToken(Long ownerId) {
        CachedToken hit = tokens.get(ownerId);
        if (hit != null && hit.expiresAt() > System.currentTimeMillis() + 60_000) {
            return hit.value();
        }
        GoogleDriveConnection connection = connections.findByOwnerId(ownerId)
                .orElseThrow(() -> new IllegalStateException(
                        "Google Drive is not connected. Connect your Google Drive account."));
        String refreshToken;
        try {
            refreshToken = crypto.decrypt(connection.getRefreshToken());
        } catch (RuntimeException error) {
            throw new IllegalStateException(
                    "Google Drive connection could not be read. Connect Google Drive again.");
        }

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        form.add("refresh_token", refreshToken);
        form.add("grant_type", "refresh_token");

        Map<?, ?> body;
        try {
            body = http.post()
                    .uri(TOKEN_ENDPOINT)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(Map.class);
        } catch (RuntimeException failed) {
            tokens.remove(ownerId);
            throw new IllegalStateException(
                    "Google Drive connection expired. Connect your Google Drive account again.");
        }
        Object access = body == null ? null : body.get("access_token");
        if (access == null || access.toString().isBlank()) {
            throw new IllegalStateException(
                    "Google Drive did not return an access token. Connect Google Drive again.");
        }
        long expiresIn = 3600;
        Object seconds = body.get("expires_in");
        if (seconds instanceof Number number) {
            expiresIn = number.longValue();
        } else if (seconds != null) {
            try {
                expiresIn = Long.parseLong(seconds.toString());
            } catch (NumberFormatException ignored) {
                // keep default
            }
        }
        tokens.put(ownerId, new CachedToken(access.toString(),
                System.currentTimeMillis() + expiresIn * 1000L));
        return access.toString();
    }

    @Transactional
    public void disconnect(Long ownerId) {
        connections.deleteByOwnerId(ownerId);
        tokens.remove(ownerId);
    }

    public String connectedRedirect() {
        return frontendUrl + "/studio/events?drive=connected";
    }

    public String errorRedirect() {
        return frontendUrl + "/studio/events?drive=error";
    }
}
