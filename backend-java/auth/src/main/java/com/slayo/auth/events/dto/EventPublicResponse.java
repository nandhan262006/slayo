package com.slayo.auth.events.dto;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.time.OffsetDateTime;

@JsonNaming(PropertyNamingStrategies.LowerCamelCaseStrategy.class)
public record EventPublicResponse(
        String slug,
        String name,
        OffsetDateTime createdAt,
        OffsetDateTime lastSyncedAt,
        long photoCount
) {
}
