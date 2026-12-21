package com.slayo.auth.service;

import com.slayo.auth.gallery.security.RateLimiter;
import com.slayo.auth.model.OtpCode;
import com.slayo.auth.repository.OtpCodeRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;

@Service
public class OtpService {

    private static final int CODE_BOUND = 1_000_000;
    private static final long REQUEST_WINDOW_MS = 15 * 60 * 1000L;
    private static final int REQUEST_MAX = 5;
    private static final long VERIFY_WINDOW_MS = 15 * 60 * 1000L;
    private static final int VERIFY_MAX = 30;

    private final OtpCodeRepository codes;
    private final EmailService emailService;
    private final RateLimiter rateLimiter;
    private final TransactionTemplate requiresNewTx;
    private final SecureRandom random = new SecureRandom();
    private final byte[] secret;
    private final long expiryMinutes;
    private final int maxAttempts;

    @Autowired
    public OtpService(
            OtpCodeRepository codes,
            EmailService emailService,
            RateLimiter rateLimiter,
            PlatformTransactionManager transactionManager,
            @Value("${slayo.otp.secret}") String secret,
            @Value("${slayo.otp.expiry-minutes}") long expiryMinutes,
            @Value("${slayo.otp.max-attempts}") int maxAttempts) {
        this.codes = codes;
        this.emailService = emailService;
        this.rateLimiter = rateLimiter;
        if (transactionManager == null) {
            this.requiresNewTx = null;
        } else {
            this.requiresNewTx = new TransactionTemplate(transactionManager);
            this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        }
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        this.expiryMinutes = expiryMinutes;
        this.maxAttempts = maxAttempts;
    }

    /** Test-friendly constructor without a transaction manager (direct saves). */
    public OtpService(
            OtpCodeRepository codes,
            EmailService emailService,
            RateLimiter rateLimiter,
            String secret,
            long expiryMinutes,
            int maxAttempts) {
        this(codes, emailService, rateLimiter, null, secret, expiryMinutes, maxAttempts);
    }

    /** Generates a fresh 6-digit code, invalidates older ones, and emails it. */
    @Transactional
    public void issue(String email) {
        String normalized = normalize(email);
        if (!rateLimiter.check("otp:req:" + normalized, REQUEST_MAX, REQUEST_WINDOW_MS)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many requests, try again later");
        }

        String code = String.format("%06d", random.nextInt(CODE_BOUND));
        codes.deleteByEmail(normalized);

        OtpCode entry = new OtpCode();
        entry.setEmail(normalized);
        entry.setCodeHash(hash(normalized, code));
        entry.setExpiresAt(OffsetDateTime.now().plus(expiryMinutes, ChronoUnit.MINUTES));
        codes.save(entry);

        emailService.sendCode(normalized, code);
    }

    /**
     * Confirms the code for an email; throws on any failure and marks it consumed on success.
     * Deliberately NOT transactional here (the caller AuthService.verifyEmail
     * is): a failed attempt must COMMIT its incremented counter before the
     * failure is thrown, or the caller's rollback would discard it and the
     * attempt cap would never accumulate. The increment therefore runs in a
     * REQUIRES_NEW transaction; the success path joins the caller's.
     */
    public void verify(String email, String code) {
        String normalized = normalize(email);
        if (!rateLimiter.check("otp:verify:" + normalized, VERIFY_MAX, VERIFY_WINDOW_MS)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many attempts, try again later");
        }

        OtpCode entry = codes.findTopByEmailAndConsumedFalseOrderByCreatedAtDesc(normalized)
                .orElseThrow(() -> invalid("invalid_code"));

        if (entry.getExpiresAt().isBefore(OffsetDateTime.now())) {
            throw invalid("invalid_code");
        }
        if (entry.getAttempts() >= maxAttempts) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "too_many_attempts");
        }

        String provided = code == null ? "" : code.trim();
        if (!constantTimeEquals(entry.getCodeHash(), hash(normalized, provided))) {
            int attempts = entry.getAttempts() + 1;
            // Commit the increment in its own transaction BEFORE throwing:
            // callers (AuthService.verifyEmail) are transactional, and the
            // exception below would otherwise roll this save back with them.
            if (requiresNewTx != null) {
                requiresNewTx.executeWithoutResult(status -> {
                    entry.setAttempts(attempts);
                    codes.save(entry);
                });
            } else {
                entry.setAttempts(attempts);
                codes.save(entry);
            }
            if (attempts >= maxAttempts) {
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "too_many_attempts");
            }
            throw invalid("invalid_code");
        }

        entry.setConsumed(true);
        codes.save(entry);
    }

    private String hash(String email, String code) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            byte[] digest = mac.doFinal((email + ":" + code).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            throw new IllegalStateException("HMAC-SHA256 not available", e);
        }
    }

    private static boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(
                a.getBytes(StandardCharsets.UTF_8),
                b.getBytes(StandardCharsets.UTF_8));
    }

    private static ResponseStatusException invalid(String reason) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, reason);
    }

    private static String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase();
    }
}
