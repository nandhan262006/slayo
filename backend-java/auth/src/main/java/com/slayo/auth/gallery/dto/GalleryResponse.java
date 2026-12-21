package com.slayo.auth.gallery.dto;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.time.OffsetDateTime;

@JsonNaming(PropertyNamingStrategies.LowerCamelCaseStrategy.class)
public record GalleryResponse(
        String slug,
        String title,
        String client,
        String driveUrl,
        String password,
        String template,
        String storage,
        boolean published,
        OffsetDateTime createdAt,
        int photoCount,
        String shareUrl,
        String clientShareUrl
) {
}
