package com.hackbank.dto;

import com.hackbank.domain.AccountTransaction;
import com.hackbank.domain.Currency;
import com.hackbank.domain.TransactionType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Account operation history entry (ledger entry)")
public record TransactionResponse(

        @Schema(description = "Ledger entry id")
        UUID id,

        @Schema(description = "Operation id; the same for both legs of a transfer")
        UUID operationId,

        @Schema(description = "Account this entry belongs to")
        UUID accountId,

        @Schema(description = "DEBIT — money left the account, CREDIT — money arrived", example = "DEBIT")
        TransactionType type,

        @Schema(description = "Operation amount (always positive)", example = "1500.00")
        BigDecimal amount,

        @Schema(description = "Account currency", example = "RUB")
        Currency currency,

        @Schema(description = "Account balance right after this operation", example = "48500.00")
        BigDecimal balanceAfter,

        @Schema(description = "Counterparty account number for transfers; null for top-ups",
                example = "40817987654321012345", nullable = true)
        String counterpartyAccountNumber,

        @Schema(description = "Operation description", example = "Dinner split")
        String description,

        @Schema(description = "Operation timestamp (UTC)")
        Instant createdAt
) {

    public static TransactionResponse from(AccountTransaction transaction) {
        return new TransactionResponse(
                transaction.getId(),
                transaction.getOperationId(),
                transaction.getAccountId(),
                transaction.getType(),
                transaction.getAmount(),
                transaction.getCurrency(),
                transaction.getBalanceAfter(),
                transaction.getCounterpartyAccountNumber(),
                transaction.getDescription(),
                transaction.getCreatedAt()
        );
    }
}
