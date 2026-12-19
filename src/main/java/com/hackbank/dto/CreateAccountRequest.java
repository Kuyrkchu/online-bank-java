package com.hackbank.dto;

import com.hackbank.domain.Currency;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Open a new account in RUB, USD or EUR")
public record CreateAccountRequest(

        @Schema(description = "Account currency", example = "RUB", allowableValues = {"RUB", "USD", "EUR"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "currency must not be null")
        Currency currency
) {
}
