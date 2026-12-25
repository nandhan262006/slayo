package com.slayo.auth.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtServiceTest {

    private final JwtService jwt = new JwtService(
            "test-secret-that-is-long-enough-for-hs256-signing", 60);

    @Test
    void galleryUnlockTokenIsScopedToItsSlug() {
        String token = jwt.createGalleryUnlock("june-family", 7);

        assertTrue(jwt.isValidGalleryUnlock(token, "june-family"));
        assertFalse(jwt.isValidGalleryUnlock(token, "other-gallery"));
        assertFalse(jwt.isValidGalleryUnlock(null, "june-family"));
        assertFalse(jwt.isValidGalleryUnlock("not-a-token", "june-family"));
    }

    @Test
    void accessTokenIsNotAcceptedAsAGalleryUnlock() {
        String access = jwt.createAccessToken(42L);

        assertFalse(jwt.isValidGalleryUnlock(access, "42"));
    }
}
