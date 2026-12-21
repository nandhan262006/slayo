package com.slayo.auth.service;

import com.slayo.auth.dto.LoginRequest;
import com.slayo.auth.dto.RegisterRequest;
import com.slayo.auth.dto.TokenResponse;
import com.slayo.auth.dto.UserResponse;
import com.slayo.auth.dto.UserUpdateRequest;
import com.slayo.auth.model.User;
import com.slayo.auth.repository.UserRepository;
import com.slayo.auth.security.JwtService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final OtpService otpService;

    public AuthService(
            UserRepository users,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            OtpService otpService) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.otpService = otpService;
    }

    @Transactional
    public UserResponse register(RegisterRequest request) {
        String email = normalize(request.email());
        if (users.existsByEmail(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already registered");
        }

        User user = new User();
        user.setEmail(email);
        user.setHashedPassword(passwordEncoder.encode(request.password()));
        user.setStudioName(request.studioName() == null ? "" : request.studioName());
        user.setEmailVerified(false);

        UserResponse created = UserResponse.from(users.save(user));
        otpService.issue(email);
        return created;
    }

    @Transactional
    public UserResponse updateProfile(Long userId, UserUpdateRequest request) {
        User user = users.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid token"));
        if (request.studioName() != null) {
            String next = request.studioName().trim();
            if (next.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "studio_name cannot be blank");
            }
            user.setStudioName(next);
        }
        return UserResponse.from(user);
    }

    public TokenResponse login(LoginRequest request) {
        User user = users.findByEmail(normalize(request.email())).orElse(null);
        if (user == null || !passwordEncoder.matches(request.password(), user.getHashedPassword())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }
        if (!user.isEmailVerified()) {
            // Send a fresh code so the client can truthfully say one is on its
            // way; failures (e.g. the issue rate limit) must not mask the 403.
            try {
                otpService.issue(normalize(request.email()));
            } catch (RuntimeException ignored) {
                // The 403 below still drives the client to the verify step,
                // where the resend button can issue a code once allowed.
            }
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "email_unverified");
        }
        return TokenResponse.bearer(jwtService.createAccessToken(user.getId()));
    }

    /**
     * Sends a new verification code. Always succeeds from the caller's view so
     * an attacker cannot probe which emails are registered.
     */
    public void requestVerification(String rawEmail) {
        String email = normalize(rawEmail);
        users.findByEmail(email)
                .filter(user -> !user.isEmailVerified())
                .ifPresent(user -> otpService.issue(email));
    }

    /** Checks the code, flips the account to verified, and signs the user in. */
    @Transactional
    public TokenResponse verifyEmail(String rawEmail, String code) {
        String email = normalize(rawEmail);
        User user = users.findByEmail(email)
                .filter(found -> !found.isEmailVerified())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "invalid_code"));

        otpService.verify(email, code);

        user.setEmailVerified(true);
        users.save(user);
        return TokenResponse.bearer(jwtService.createAccessToken(user.getId()));
    }

    private static String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase();
    }
}
