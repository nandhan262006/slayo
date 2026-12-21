package com.slayo.auth.events.dto;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.time.OffsetDateTime;

@JsonNaming(PropertyNamingStrategies.LowerCamelCaseStrategy.class)
public record EventResponse(
        Long id,
        String name,
        String slug,
        String driveFolderId,
        String driveFolderUrl,
        String syncStatus,
        OffsetDateTime lastSyncedAt,
        String lastSyncError,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        int photoCount,
        int syncProcessed,
        int syncTotal,
        Long coverImageId,
        String coverUrl,
        String galleryPath
) {
}
