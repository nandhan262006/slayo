package com.slayo.auth.gallery.dto;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.time.Instant;

@JsonNaming(PropertyNamingStrategies.LowerCamelCaseStrategy.class)
public record PhotoUploadTicket(
        String id,
        String uploadUrl,
        String contentType,
        Instant expiresAt
) {
}
