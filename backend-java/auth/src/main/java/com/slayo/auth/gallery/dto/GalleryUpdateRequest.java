package com.slayo.auth.gallery.dto;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

@JsonNaming(PropertyNamingStrategies.LowerCamelCaseStrategy.class)
public record GalleryUpdateRequest(
        String title,
        String client,
        Boolean published,
        String password,
        String template
) {
}
