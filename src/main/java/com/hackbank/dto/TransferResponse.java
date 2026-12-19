package com.hackbank.dto;

import com.hackbank.domain.Currency;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Completed transfer with both accounts after the operation")
public record TransferResponse(

        @Schema(description = "Operation id shared by the DEBIT and CREDIT history entries")
        UUID operationId,

        @Schema(description = "Source account after the transfer")
        AccountResponse fromAccount,

        @Schema(description = "Destination account after the transfer")
        AccountResponse toAccount,

        @Schema(description = "Transferred amount", example = "1500.00")
        BigDecimal amount,

        @Schema(description = "Currency of the operation", example = "RUB")
        Currency currency,

        @Schema(description = "Operation description", example = "Dinner split")
        String description,

        @Schema(description = "Operation timestamp (UTC)")
        Instant createdAt
) {
}
