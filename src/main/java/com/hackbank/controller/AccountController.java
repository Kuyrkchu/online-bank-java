package com.hackbank.controller;

import com.hackbank.domain.TransactionType;
import com.hackbank.dto.AccountResponse;
import com.hackbank.dto.CreateAccountRequest;
import com.hackbank.dto.PageResponse;
import com.hackbank.dto.TopUpRequest;
import com.hackbank.dto.TransactionResponse;
import com.hackbank.exception.ApiException;
import com.hackbank.security.AuthenticatedUser;
import com.hackbank.service.AccountService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/accounts")
@Tag(name = "Accounts", description = "Own accounts, mock top-ups and account operation history")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping
    @Operation(summary = "List accounts of the authenticated user")
    public ResponseEntity<List<AccountResponse>> listAccounts(
            @AuthenticationPrincipal AuthenticatedUser principal
    ) {
        return ResponseEntity.ok(accountService.getAccounts(principal.id()));
    }

    @PostMapping
    @Operation(
            summary = "Open an account in RUB, USD or EUR",
            description = "Creates an account with a unique mock 20-digit number and zero balance."
    )
    @ApiResponse(responseCode = "201", description = "Account opened")
    @ApiResponse(responseCode = "400", description = "Unsupported currency or validation error")
    public ResponseEntity<AccountResponse> createAccount(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody CreateAccountRequest request
    ) {
        AccountResponse account = accountService.createAccount(principal.id(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(account);
    }

    @PostMapping("/{accountId}/top-up")
    @Operation(
            summary = "Top up an account (mock operation)",
            description = "Credits the account without any real payment provider and records a CREDIT history entry. "
                    + "Only the account owner can top up the account."
    )
    @ApiResponse(responseCode = "200", description = "Account credited; CREDIT ledger entry returned")
    @ApiResponse(responseCode = "400", description = "Validation error")
    @ApiResponse(responseCode = "404", description = "Account not found or belongs to another user")
    @ApiResponse(responseCode = "422", description = "Balance limit exceeded")
    public ResponseEntity<TransactionResponse> topUp(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID accountId,
            @Valid @RequestBody TopUpRequest request
    ) {
        return ResponseEntity.ok(accountService.topUp(principal.id(), accountId, request));
    }

    @GetMapping("/{accountId}/transactions")
    @Operation(
            summary = "Get account operation history (paginated)",
            description = "Returns ledger entries of the account, newest first. Supports filtering by type (DEBIT/CREDIT) "
                    + "and by inclusive date-time range [from, to]. Only the account owner can view its history."
    )
    @ApiResponse(responseCode = "200", description = "History page")
    @ApiResponse(responseCode = "400", description = "Invalid pagination, type or date range")
    @ApiResponse(responseCode = "404", description = "Account not found or belongs to another user")
    public ResponseEntity<PageResponse<TransactionResponse>> getHistory(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID accountId,
            @Parameter(description = "Filter by operation type", example = "DEBIT")
            @RequestParam(name = "type", required = false) TransactionType type,
            @Parameter(description = "Inclusive range start, ISO-8601 instant (UTC preferred)", example = "2026-12-19T00:00:00Z")
            @RequestParam(name = "from", required = false) String from,
            @Parameter(description = "Inclusive range end, ISO-8601 instant (UTC preferred)", example = "2026-12-19T23:59:59Z")
            @RequestParam(name = "to", required = false) String to,
            @Parameter(description = "Zero-based page index", example = "0")
            @RequestParam(name = "page", defaultValue = "0") int page,
            @Parameter(description = "Page size, 1..100", example = "20")
            @RequestParam(name = "size", defaultValue = "20") int size
    ) {
        Instant fromInstant = parseInstantParameter(from, "from");
        Instant toInstant = parseInstantParameter(to, "to");
        return ResponseEntity.ok(accountService.getAccountTransactions(
                principal.id(), accountId, type, fromInstant, toInstant, page, size
        ));
    }

    private Instant parseInstantParameter(String rawValue, String parameterName) {
        if (rawValue == null || rawValue.isBlank()) {
            return null;
        }
        String value = rawValue.trim();
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException ignored) {
            try {
                return OffsetDateTime.parse(value).toInstant();
            } catch (DateTimeParseException ex) {
                throw new ApiException(
                        HttpStatus.BAD_REQUEST,
                        "INVALID_REQUEST",
                        "Invalid value for parameter '" + parameterName
                                + "': expected ISO-8601 instant, e.g. 2026-12-19T00:00:00Z"
                );
            }
        }
    }
}
