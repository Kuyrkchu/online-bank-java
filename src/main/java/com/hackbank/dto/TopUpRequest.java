package com.hackbank.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

@Schema(description = "Mock account top-up request")
public record TopUpRequest(

        @Schema(description = "Amount to add, positive, at most 2 decimal places", example = "2500.00",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "amount must not be null")
        @DecimalMin(value = "0.01", message = "amount must be at least 0.01")
        @Digits(integer = 15, fraction = 2, message = "amount must have at most 15 integer digits and 2 decimal places")
        BigDecimal amount,

        @Schema(description = "Optional operation description", example = "Cash deposit at mock ATM", maxLength = 255)
        @Size(max = 255, message = "description must be at most 255 characters")
        String description
) {
}
