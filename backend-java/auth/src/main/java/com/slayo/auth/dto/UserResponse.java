package com.slayo.auth.dto;

import com.slayo.auth.model.User;

import java.time.OffsetDateTime;

public record UserResponse(
        Long id,
        String email,
        String studioName,
        boolean isSuperadmin,
        boolean emailVerified,
        OffsetDateTime createdAt
) {
    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getStudioName(),
                user.isSuperadmin(),
                user.isEmailVerified(),
                user.getCreatedAt()
        );
    }
}
