package com.hackbank.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Login request")
public record LoginRequest(

        @Schema(description = "Registered email", example = "demo@bank.local",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "email must not be blank")
        @Email(message = "must be a valid email address")
        @Size(max = 254, message = "email must be at most 254 characters")
        String email,

        @Schema(description = "Account password", example = "Demo12345!",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "password must not be blank")
        @Size(max = 200, message = "password is too long")
        String password
) {
}
