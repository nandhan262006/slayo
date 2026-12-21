package com.slayo.auth.gallery.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Installs the CORS rules the bucket needs for browser-side presigned PUTs
 * once at startup. Best-effort: if R2 rejects the config (or the network
 * hiccups) uploads via presign will fail with a CORS error until this
 * succeeds, so log loudly instead of crashing.
 */
@Component
public class R2CorsWarmup implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(R2CorsWarmup.class);

    private final R2StorageService r2;

    public R2CorsWarmup(R2StorageService r2) {
        this.r2 = r2;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!r2.configured()) {
            return;
        }
        try {
            r2.ensureCors();
            log.info("[R2] CORS rules installed for direct browser uploads");
        } catch (RuntimeException error) {
            log.error(
                    "[R2] Could not install CORS rules ({}). Direct browser uploads "
                            + "will fail until CORS allows PUT from your site origin — "
                            + "set it in the Cloudflare dashboard if this keeps failing.",
                    error.getMessage());
        }
    }
}
