package com.slayo.auth.web;

import com.slayo.auth.dto.OtpRequest;
import com.slayo.auth.dto.OtpVerifyRequest;
import com.slayo.auth.dto.TokenResponse;
import com.slayo.auth.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth/otp")
public class OtpController {

    private final AuthService authService;

    public OtpController(AuthService authService) {
        this.authService = authService;
    }

    /** Resend the verification code. Always 202, whether or not the email exists. */
    @PostMapping("/request")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void request(@Valid @RequestBody OtpRequest request) {
        authService.requestVerification(request.email());
    }

    /** Verify the code; returns a JWT so the client is signed in immediately. */
    @PostMapping("/verify")
    public TokenResponse verify(@Valid @RequestBody OtpVerifyRequest request) {
        return authService.verifyEmail(request.email(), request.code());
    }
}
