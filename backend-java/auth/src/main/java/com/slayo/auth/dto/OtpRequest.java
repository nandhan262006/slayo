package com.slayo.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record OtpRequest(
        @NotBlank(message = "email is required")
        @Email(message = "invalid email address")
        String email
) {
}
