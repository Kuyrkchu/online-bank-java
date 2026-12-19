package com.hackbank.dto;

import com.hackbank.domain.Account;
import com.hackbank.domain.Currency;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Bank account")
public record AccountResponse(

        @Schema(description = "Account id", example = "8b1c4a8e-6a1b-4f0e-9a1e-6d6f0f6a9b10")
        UUID id,

        @Schema(description = "Mock 20-digit account number", example = "40817012345678901234")
        String accountNumber,

        @Schema(description = "Current balance with 2 decimal places", example = "50000.00")
        BigDecimal balance,

        @Schema(description = "Account currency", example = "RUB")
        Currency currency,

        @Schema(description = "Opening timestamp (UTC)", example = "2026-12-19T10:15:30.123456Z")
        Instant createdAt
) {

    public static AccountResponse from(Account account) {
        return new AccountResponse(
                account.getId(),
                account.getAccountNumber(),
                account.getBalance(),
                account.getCurrency(),
                account.getCreatedAt()
        );
    }
}
