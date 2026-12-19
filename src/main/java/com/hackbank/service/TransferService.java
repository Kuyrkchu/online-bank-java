package com.hackbank.service;

import com.hackbank.domain.Account;
import com.hackbank.domain.AccountTransaction;
import com.hackbank.domain.Currency;
import com.hackbank.domain.TransactionType;
import com.hackbank.domain.User;
import com.hackbank.dto.AccountResponse;
import com.hackbank.dto.TransferRequest;
import com.hackbank.dto.TransferResponse;
import com.hackbank.exception.ApiException;
import com.hackbank.repository.AccountPreview;
import com.hackbank.repository.AccountRepository;
import com.hackbank.repository.AccountTransactionRepository;
import com.hackbank.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class TransferService {

    private final AccountRepository accountRepository;
    private final UserRepository userRepository;
    private final AccountTransactionRepository transactionRepository;

    public TransferService(
            AccountRepository accountRepository,
            UserRepository userRepository,
            AccountTransactionRepository transactionRepository
    ) {
        this.accountRepository = accountRepository;
        this.userRepository = userRepository;
        this.transactionRepository = transactionRepository;
    }

    /**
     * Атомарно переводит деньги между двумя счетами.
     * <p>
     * Получатель задаётся либо 20-значным номером счёта (свой второй счёт или счёт другого пользователя),
     * либо email (выбирается счёт получателя в валюте счёта-источника). Оба изменения баланса и обе записи
     * журнала фиксируются в одной транзакции БД; блокировки строк на запись берутся в детерминированном
     * порядке (по id счёта), чтобы избежать взаимных блокировок (deadlock) при встречных переводах.
     */
    @Transactional
    public TransferResponse transfer(UUID userId, TransferRequest request) {
        if (request == null || request.fromAccountId() == null) {
            throw ApiException.badRequest("fromAccountId must not be null");
        }
        BigDecimal amount = Money.requirePositiveAmount(request.amount());
        String targetNumber = trimToNull(request.toAccountNumber());
        String targetEmail = trimToNull(request.toEmail());
        if ((targetNumber == null) == (targetEmail == null)) {
            throw ApiException.badRequest("Provide exactly one of toAccountNumber or toEmail");
        }
        String description = Money.normalizeDescription(request.description(), "Transfer");

        // Проверка без блокировки через проекцию: валидируем владельца и узнаём валюту источника до выбора
        // получателя по email. Сущности Account намеренно не загружаются, чтобы блокирующие запросы ниже
        // прочитали свежие строки (с актуальными @Version и балансом), а не переиспользовали устаревшие управляемые сущности.
        AccountPreview sourcePreview = accountRepository.findPreviewById(request.fromAccountId())
                .orElseThrow(() -> ApiException.notFound("Account not found"));
        if (!sourcePreview.ownerId().equals(userId)) {
            throw ApiException.notFound("Account not found");
        }
        if (sourcePreview.ownerBlocked()) {
            throw ApiException.userBlocked("User is blocked");
        }

        UUID sourceAccountId = sourcePreview.id();
        UUID targetAccountId = targetNumber != null
                ? resolveTargetByAccountNumber(targetNumber)
                : resolveTargetByEmail(targetEmail, userId, sourceAccountId, sourcePreview.currency());

        if (targetAccountId.equals(sourceAccountId)) {
            throw ApiException.badRequest("Cannot transfer to the same account");
        }

        // Блокируем обе строки в порядке возрастания id, чтобы предотвратить deadlock.
        UUID firstId = sourceAccountId.compareTo(targetAccountId) < 0 ? sourceAccountId : targetAccountId;
        UUID secondId = firstId.equals(sourceAccountId) ? targetAccountId : sourceAccountId;
        Account first = accountRepository.findByIdForUpdate(firstId)
                .orElseThrow(() -> ApiException.notFound("Account not found"));
        Account second = accountRepository.findByIdForUpdate(secondId)
                .orElseThrow(() -> ApiException.notFound("Account not found"));

        Account source = first.getId().equals(sourceAccountId) ? first : second;
        Account target = first.getId().equals(targetAccountId) ? first : second;

        // Повторно проверяем владельца и состояние под блокировками по свежим данным из БД.
        if (!source.getOwner().getId().equals(userId)) {
            throw ApiException.notFound("Account not found");
        }
        if (source.getOwner().isBlocked()) {
            throw ApiException.userBlocked("User is blocked");
        }
        if (target.getOwner().isBlocked()) {
            throw ApiException.unprocessable("Recipient is blocked");
        }
        if (source.getCurrency() != target.getCurrency()) {
            throw ApiException.unprocessable(
                    "Cross-currency transfers are not supported; both accounts must use " + source.getCurrency()
            );
        }

        BigDecimal newSourceBalance = Money.subtract(source.getBalance(), amount);
        BigDecimal newTargetBalance = Money.add(target.getBalance(), amount);

        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        UUID operationId = UUID.randomUUID();

        source.setBalance(newSourceBalance);
        target.setBalance(newTargetBalance);
        accountRepository.save(source);
        accountRepository.save(target);

        AccountTransaction debit = new AccountTransaction(
                source,
                operationId,
                TransactionType.DEBIT,
                amount,
                newSourceBalance,
                target.getAccountNumber(),
                description,
                now
        );
        AccountTransaction credit = new AccountTransaction(
                target,
                operationId,
                TransactionType.CREDIT,
                amount,
                newTargetBalance,
                source.getAccountNumber(),
                description,
                now
        );
        transactionRepository.save(debit);
        transactionRepository.save(credit);

        return new TransferResponse(
                operationId,
                AccountResponse.from(source),
                AccountResponse.from(target),
                amount,
                source.getCurrency(),
                description,
                now
        );
    }

    private UUID resolveTargetByAccountNumber(String accountNumber) {
        AccountPreview target = accountRepository.findPreviewByAccountNumber(accountNumber)
                .orElseThrow(() -> ApiException.notFound("Recipient account not found"));
        return target.id();
    }

    private UUID resolveTargetByEmail(String rawEmail, UUID userId, UUID sourceAccountId, Currency sourceCurrency) {
        String email = rawEmail.toLowerCase(Locale.ROOT);
        User recipient = userRepository.findByEmail(email)
                .orElseThrow(() -> ApiException.notFound("Recipient not found"));

        boolean sameOwner = recipient.getId().equals(userId);
        List<UUID> candidates = accountRepository.findIdsByOwnerIdAndCurrency(recipient.getId(), sourceCurrency)
                .stream()
                .filter(accountId -> !(sameOwner && accountId.equals(sourceAccountId)))
                .toList();

        if (candidates.isEmpty()) {
            throw ApiException.unprocessable(
                    "Recipient has no " + sourceCurrency + " account available for this transfer"
            );
        }
        if (candidates.size() > 1) {
            throw ApiException.conflict(
                    "Recipient has multiple " + sourceCurrency + " accounts; specify toAccountNumber"
            );
        }
        return candidates.get(0);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
