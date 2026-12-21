package com.slayo.auth.web;

import com.slayo.auth.events.service.DriveOAuthService;
import com.slayo.auth.google.GoogleAuthService;
import com.slayo.auth.model.User;
import com.slayo.auth.repository.UserRepository;
import com.slayo.auth.security.JwtService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/auth/google")
public class GoogleController {

    private final GoogleAuthService google;
    private final JwtService jwtService;
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final DriveOAuthService driveOAuth;

    public GoogleController(
            GoogleAuthService google,
            JwtService jwtService,
            UserRepository users,
            PasswordEncoder passwordEncoder,
            DriveOAuthService driveOAuth) {
        this.google = google;
        this.jwtService = jwtService;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.driveOAuth = driveOAuth;
    }

    @GetMapping("/status")
    public Map<String, Boolean> status() {
        return Map.of("enabled", google.configured());
    }

    @GetMapping("/login")
    public ResponseEntity<Void> login() {
        if (!google.configured()) {
            return redirect(google.frontendError("google_disabled"));
        }
        return redirect(google.buildConsentRedirect(jwtService.createState()));
    }

    @GetMapping("/callback")
    public ResponseEntity<Void> callback(
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String error) {
        // A Drive OAuth state links the callback to a signed-in studio instead of login.
        Long driveOwner = jwtService.parseDriveState(state);
        if (driveOwner != null) {
            if (error != null || code == null) {
                return redirect(driveOAuth.errorRedirect());
            }
            try {
                driveOAuth.handleCallback(driveOwner, code);
                return redirect(driveOAuth.connectedRedirect());
            } catch (RuntimeException failed) {
                return redirect(driveOAuth.errorRedirect());
            }
        }

        if (error != null || code == null || !jwtService.isValidState(state)) {
            return redirect(google.frontendError("google_failed"));
        }

        Map<?, ?> info;
        try {
            info = google.fetchUserInfo(google.exchangeCode(code));
        } catch (RuntimeException exchangeFailed) {
            return redirect(google.frontendError("google_failed"));
        }

        Object emailClaim = info.get("email");
        String email = (emailClaim == null ? "" : emailClaim.toString()).trim().toLowerCase();
        boolean verified = Boolean.TRUE.equals(info.get("email_verified"))
                || "true".equalsIgnoreCase(String.valueOf(info.get("email_verified")));

        if (email.isEmpty() || !verified) {
            return redirect(google.frontendError("google_unverified"));
        }

        User user = users.findByEmail(email).orElseGet(() -> {
            User created = new User();
            created.setEmail(email);
            created.setHashedPassword(passwordEncoder.encode(UUID.randomUUID().toString()));
            created.setStudioName(truncateName(info.get("name")));
            return users.save(created);
        });

        return redirect(google.frontendRedirect(jwtService.createAccessToken(user.getId())));
    }

    private static String truncateName(Object name) {
        String value = name == null ? "" : name.toString();
        return value.length() > 120 ? value.substring(0, 120) : value;
    }

    private static ResponseEntity<Void> redirect(String url) {
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(url)).build();
    }
}
