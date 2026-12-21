package com.slayo.auth.gallery.dto;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

@JsonNaming(PropertyNamingStrategies.LowerCamelCaseStrategy.class)
public record PhotoResponse(
        String id,
        String name,
        String mimeType,
        String thumb,
        String view,
        String download,
        Long size
) {
}
