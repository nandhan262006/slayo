package com.slayo.auth.events.dto;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

@JsonNaming(PropertyNamingStrategies.LowerCamelCaseStrategy.class)
public record EventsConfigResponse(
        boolean drive,
        boolean r2,
        boolean driveConnected,
        boolean oauthAvailable
) {
}
