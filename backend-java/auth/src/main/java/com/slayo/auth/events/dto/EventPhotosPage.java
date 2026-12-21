package com.slayo.auth.events.dto;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.time.OffsetDateTime;
import java.util.List;

@JsonNaming(PropertyNamingStrategies.LowerCamelCaseStrategy.class)
public record EventPhotosPage(
        List<EventPhotoResponse> photos,
        int page,
        int pageSize,
        long total,
        boolean hasMore,
        OffsetDateTime lastSyncedAt
) {
}
