package com.hackbank.controller;

import com.hackbank.dto.TransferRequest;
import com.hackbank.dto.TransferResponse;
import com.hackbank.security.AuthenticatedUser;
import com.hackbank.service.TransferService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/transfers")
@Tag(name = "Transfers", description = "Atomic transfers between own accounts or to another user by account number/email")
public class TransferController {

    private final TransferService transferService;

    public TransferController(TransferService transferService) {
        this.transferService = transferService;
    }

    @PostMapping
    @Operation(
            summary = "Transfer money",
            description = """
                    Transfers money from one of your accounts to:
                    - another own account (specify its toAccountNumber);
                    - another user's account by 20-digit toAccountNumber;
                    - another user's account by toEmail (their account in the source currency is selected;
                      if they have several accounts in that currency, specify toAccountNumber).
                    Provide exactly one of toAccountNumber / toEmail. The source and destination accounts must have
                    the same currency. Funds are checked and both balances plus both history entries are committed
                    atomically under row locks.
                    """
    )
    @ApiResponse(responseCode = "201", description = "Transfer completed")
    @ApiResponse(responseCode = "400", description = "Validation error, both/neither destination, or transfer to the same account")
    @ApiResponse(responseCode = "404", description = "Source/target account or recipient not found")
    @ApiResponse(responseCode = "409", description = "Ambiguous email destination (several accounts in the currency)")
    @ApiResponse(responseCode = "422", description = "Insufficient funds, cross-currency transfer, blocked recipient or balance limit exceeded")
    public ResponseEntity<TransferResponse> transfer(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody TransferRequest request
    ) {
        TransferResponse response = transferService.transfer(principal.id(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
