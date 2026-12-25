package com.slayo.auth.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtService {

    private final SecretKey key;
    private final long expiresMinutes;

    public JwtService(
            @Value("${slayo.jwt.secret}") String secret,
            @Value("${slayo.jwt.expires-minutes}") long expiresMinutes) {
        // HS256 needs a 256-bit key; deriving one with SHA-256 lets any JWT_SECRET work.
        this.key = Keys.hmacShaKeyFor(sha256(secret));
        this.expiresMinutes = expiresMinutes;
    }

    private static final String STATE_PURPOSE = "oauth_state";
    private static final String DRIVE_STATE_PURPOSE = "drive_oauth_state";
    private static final String GALLERY_UNLOCK_PURPOSE = "gallery_unlock";
    private final java.util.Map<String, Long> usedStates = new java.util.concurrent.ConcurrentHashMap<>();

    public String createAccessToken(long userId) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(expiresMinutes, ChronoUnit.MINUTES)))
                .signWith(key)
                .compact();
    }

    public Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public long parseUserId(String token) {
        return Long.parseLong(parse(token).getSubject());
    }

    /** Short-lived signed nonce used as the OAuth "state" (CSRF protection). */
    public String createState() {
        Instant now = Instant.now();
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .claim("purpose", STATE_PURPOSE)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(5, ChronoUnit.MINUTES)))
                .signWith(key)
                .compact();
    }

    /**
     * Each state must be a real state token (not an access token), must not be
     * expired, and can be used only once.
     */
    public boolean isValidState(String state) {
        if (state == null || state.isBlank()) {
            return false;
        }
        try {
            Claims claims = parse(state);
            if (!STATE_PURPOSE.equals(claims.get("purpose")) || claims.getSubject() != null) {
                return false;
            }
            String id = claims.getId();
            if (id == null || claims.getExpiration() == null
                    || claims.getExpiration().getTime() < System.currentTimeMillis()) {
                return false;
            }
            long now = System.currentTimeMillis();
            usedStates.values().removeIf(expiresAt -> expiresAt < now);
            return usedStates.putIfAbsent(id, claims.getExpiration().getTime()) == null;
        } catch (RuntimeException invalid) {
            return false;
        }
    }

    /** Short-lived signed nonce that links a Drive OAuth consent to one studio. */
    public String createDriveState(long userId) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .id(UUID.randomUUID().toString())
                .claim("purpose", DRIVE_STATE_PURPOSE)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(10, ChronoUnit.MINUTES)))
                .signWith(key)
                .compact();
    }

    /** Validates and consumes a Drive OAuth state. Returns the studio id or null. */
    public Long parseDriveState(String state) {
        if (state == null || state.isBlank()) {
            return null;
        }
        try {
            Claims claims = parse(state);
            if (!DRIVE_STATE_PURPOSE.equals(claims.get("purpose")) || claims.getSubject() == null) {
                return null;
            }
            String id = claims.getId();
            if (id == null || claims.getExpiration() == null
                    || claims.getExpiration().getTime() < System.currentTimeMillis()) {
                return null;
            }
            long now = System.currentTimeMillis();
            usedStates.values().removeIf(expiresAt -> expiresAt < now);
            if (usedStates.putIfAbsent(id, claims.getExpiration().getTime()) != null) {
                return null;
            }
            return Long.valueOf(claims.getSubject());
        } catch (RuntimeException invalid) {
            return null;
        }
    }

    /** Signed, expiring token stored in the gallery unlock cookie (never the password). */
    public String createGalleryUnlock(String slug, long days) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(slug)
                .claim("purpose", GALLERY_UNLOCK_PURPOSE)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(Math.max(1, days), ChronoUnit.DAYS)))
                .signWith(key)
                .compact();
    }

    /** True when the token is an unexpired unlock token for this exact gallery slug. */
    public boolean isValidGalleryUnlock(String token, String slug) {
        if (token == null || token.isBlank() || slug == null || slug.isBlank()) {
            return false;
        }
        try {
            Claims claims = parse(token);
            if (!GALLERY_UNLOCK_PURPOSE.equals(claims.get("purpose"))) {
                return false;
            }
            if (!slug.equals(claims.getSubject())) {
                return false;
            }
            Date expiration = claims.getExpiration();
            return expiration != null && expiration.getTime() > System.currentTimeMillis();
        } catch (RuntimeException invalid) {
            return false;
        }
    }

    private static byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
