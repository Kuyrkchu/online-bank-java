package com.hackbank.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

@Schema(description = """
        Transfer from one of your accounts.
        Provide exactly one destination: toAccountNumber (own or another user's account) or toEmail
        (the recipient's account in the source account currency is selected automatically).
        Both accounts must have the same currency.
        """)
public record TransferRequest(

        @Schema(description = "Source account id owned by the authenticated user",
                example = "8b1c4a8e-6a1b-4f0e-9a1e-6d6f0f6a9b10", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "fromAccountId must not be null")
        UUID fromAccountId,

        @Schema(description = "Destination 20-digit account number (own second account or another user's account)",
                example = "40817012345678901234")
        @Pattern(regexp = "\\d{20}", message = "toAccountNumber must contain exactly 20 digits")
        String toAccountNumber,

        @Schema(description = "Destination user's email; mutually exclusive with toAccountNumber",
                example = "alice@bank.local")
        @Email(message = "toEmail must be a valid email address")
        @Size(max = 254, message = "toEmail must be at most 254 characters")
        String toEmail,

        @Schema(description = "Amount to transfer, positive, at most 2 decimal places", example = "1500.00",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "amount must not be null")
        @DecimalMin(value = "0.01", message = "amount must be at least 0.01")
        @Digits(integer = 15, fraction = 2, message = "amount must have at most 15 integer digits and 2 decimal places")
        BigDecimal amount,

        @Schema(description = "Optional operation description", example = "Dinner split", maxLength = 255)
        @Size(max = 255, message = "description must be at most 255 characters")
        String description
) {
}
