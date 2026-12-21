package com.slayo.auth.dto;

import jakarta.validation.constraints.Size;

public record UserUpdateRequest(
        @Size(max = 120, message = "studio_name must be at most 120 characters")
        String studioName
) {
}
