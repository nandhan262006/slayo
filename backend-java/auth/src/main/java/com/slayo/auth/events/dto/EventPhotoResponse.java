package com.slayo.auth.events.dto;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

@JsonNaming(PropertyNamingStrategies.LowerCamelCaseStrategy.class)
public record EventPhotoResponse(
        Long id,
        String name,
        String mimeType,
        String thumb,
        String view,
        String download,
        Long size,
        String modifiedTime
) {
}
