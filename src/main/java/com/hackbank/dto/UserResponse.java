package com.hackbank.dto;

import com.hackbank.domain.Role;
import com.hackbank.domain.User;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

@Schema(description = "User profile without credentials")
public record UserResponse(

        @Schema(description = "User id", example = "2f1c4a8e-6a1b-4f0e-9a1e-6d6f0f6a9b10")
        UUID id,

        @Schema(description = "User email", example = "demo@bank.local")
        String email,

        @Schema(description = "User role", example = "USER")
        Role role,

        @Schema(description = "Whether the user is blocked by an administrator", example = "false")
        boolean blocked,

        @Schema(description = "Registration timestamp (UTC)", example = "2026-12-19T10:15:30.123456Z")
        Instant createdAt
) {

    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getRole(),
                user.isBlocked(),
                user.getCreatedAt()
        );
    }
}
