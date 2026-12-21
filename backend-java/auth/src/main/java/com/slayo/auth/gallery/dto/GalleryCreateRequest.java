package com.slayo.auth.gallery.dto;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

@JsonNaming(PropertyNamingStrategies.LowerCamelCaseStrategy.class)
public record GalleryCreateRequest(
        String title,
        String client,
        String driveUrl,
        String password,
        String template,
        String storage
) {
}
