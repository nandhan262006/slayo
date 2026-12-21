package com.slayo.auth.gallery.dto;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.time.OffsetDateTime;

@JsonNaming(PropertyNamingStrategies.LowerCamelCaseStrategy.class)
public record GalleryPublicResponse(
        String slug,
        String title,
        String client,
        OffsetDateTime createdAt,
        String template,
        boolean hasPassword,
        int photoCount
) {
}
