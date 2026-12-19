package com.hackbank.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Неизменяемая запись журнала операций по одному счёту.
 * Перевод создаёт две записи (DEBIT для счёта-источника, CREDIT для счёта-получателя)
 * с общим operationId.
 */
@Entity
@Table(
        name = "transactions",
        indexes = {
                @Index(name = "idx_transactions_account_created", columnList = "account_id, created_at"),
                @Index(name = "idx_transactions_operation", columnList = "operation_id")
        }
)
public class AccountTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "operation_id", nullable = false, updatable = false)
    private UUID operationId;

    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 6, updatable = false)
    private TransactionType type;

    @Column(nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 3, updatable = false)
    private Currency currency;

    @Column(name = "balance_after", nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal balanceAfter;

    @Column(name = "counterparty_account_number", length = 20, updatable = false)
    private String counterpartyAccountNumber;

    @Column(nullable = false, length = 255, updatable = false)
    private String description;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AccountTransaction() {
        // для JPA
    }

    public AccountTransaction(
            Account account,
            UUID operationId,
            TransactionType type,
            BigDecimal amount,
            BigDecimal balanceAfter,
            String counterpartyAccountNumber,
            String description,
            Instant createdAt
    ) {
        this.operationId = operationId != null ? operationId : UUID.randomUUID();
        this.accountId = account.getId();
        this.type = type;
        this.amount = amount;
        this.currency = account.getCurrency();
        this.balanceAfter = balanceAfter;
        this.counterpartyAccountNumber = counterpartyAccountNumber;
        this.description = description;
        this.createdAt = createdAt;
        // accountId требует уже сохранённого счёта; конструктор вызывается только после сохранения счёта.
        if (this.accountId == null) {
            throw new IllegalStateException("Account must be persisted before recording a transaction");
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getOperationId() {
        return operationId;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public TransactionType getType() {
        return type;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public Currency getCurrency() {
        return currency;
    }

    public BigDecimal getBalanceAfter() {
        return balanceAfter;
    }

    public String getCounterpartyAccountNumber() {
        return counterpartyAccountNumber;
    }

    public String getDescription() {
        return description;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
