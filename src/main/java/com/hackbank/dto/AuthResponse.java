package com.hackbank.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Successful authentication response with a JWT access token")
public record AuthResponse(

        @Schema(description = "JWT access token; send as 'Authorization: Bearer <token>'")
        String token,

        @Schema(description = "Always Bearer", example = "Bearer")
        String tokenType,

        @Schema(description = "Token lifetime in seconds", example = "86400")
        long expiresIn,

        @Schema(description = "Authenticated user profile")
        UserResponse user
) {

    public static AuthResponse of(String token, long expiresIn, UserResponse user) {
        return new AuthResponse(token, "Bearer", expiresIn, user);
    }
}
