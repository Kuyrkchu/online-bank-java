package com.hackbank.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "New customer registration request")
public record RegisterRequest(

        @Schema(description = "Unique email; used as login", example = "ivan@example.com",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "email must not be blank")
        @Email(message = "must be a valid email address")
        @Size(max = 254, message = "email must be at most 254 characters")
        String email,

        @Schema(description = "Password, 8-72 characters", example = "StrongPass123!",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "password must not be blank")
        @Size(min = 8, max = 72, message = "password must be between 8 and 72 characters")
        String password
) {
}
