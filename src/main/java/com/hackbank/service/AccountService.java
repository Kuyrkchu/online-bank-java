package com.hackbank.service;

import com.hackbank.domain.Account;
import com.hackbank.domain.AccountTransaction;
import com.hackbank.domain.TransactionType;
import com.hackbank.domain.User;
import com.hackbank.dto.AccountResponse;
import com.hackbank.dto.CreateAccountRequest;
import com.hackbank.dto.PageResponse;
import com.hackbank.dto.TopUpRequest;
import com.hackbank.dto.TransactionResponse;
import com.hackbank.exception.ApiException;
import com.hackbank.repository.AccountRepository;
import com.hackbank.repository.AccountTransactionRepository;
import com.hackbank.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
public class AccountService {

    private static final String MOCK_ACCOUNT_PREFIX = "40817";
    private static final int ACCOUNT_NUMBER_LENGTH = 20;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_GENERATION_ATTEMPTS = 25;

    private final AccountRepository accountRepository;
    private final UserRepository userRepository;
    private final AccountTransactionRepository transactionRepository;
    private final SecureRandom secureRandom = new SecureRandom();

    public AccountService(
            AccountRepository accountRepository,
            UserRepository userRepository,
            AccountTransactionRepository transactionRepository
    ) {
        this.accountRepository = accountRepository;
        this.userRepository = userRepository;
        this.transactionRepository = transactionRepository;
    }

    @Transactional
    public AccountResponse createAccount(UUID ownerId, CreateAccountRequest request) {
        if (request == null || request.currency() == null) {
            throw ApiException.badRequest("currency must not be null");
        }
        User owner = userRepository.findById(ownerId)
                .orElseThrow(() -> ApiException.notFound("User not found"));
        if (owner.isBlocked()) {
            throw ApiException.userBlocked("User is blocked");
        }

        Account account = new Account(owner, generateUniqueAccountNumber(), request.currency());
        Account saved = accountRepository.saveAndFlush(account);
        return AccountResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<AccountResponse> getAccounts(UUID ownerId) {
        Sort sort = Sort.by(Sort.Order.asc("createdAt"), Sort.Order.asc("id"));
        return accountRepository.findByOwnerId(ownerId, sort).stream()
                .map(AccountResponse::from)
                .toList();
    }

    /**
     * Mock-пополнение: реальный платёжный провайдер не участвует, баланс просто увеличивается в одной транзакции БД.
     */
    @Transactional
    public TransactionResponse topUp(UUID userId, UUID accountId, TopUpRequest request) {
        BigDecimal amount = Money.requirePositiveAmount(request.amount());
        String description = Money.normalizeDescription(request.description(), "Mock top-up");

        Account account = accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> ApiException.notFound("Account not found"));
        if (!account.getOwner().getId().equals(userId)) {
            // Не раскрываем, что счёт существует, но принадлежит другому пользователю.
            throw ApiException.notFound("Account not found");
        }
        if (account.getOwner().isBlocked()) {
            throw ApiException.userBlocked("User is blocked");
        }

        BigDecimal newBalance = Money.add(account.getBalance(), amount);
        account.setBalance(newBalance);
        accountRepository.save(account);

        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        AccountTransaction transaction = new AccountTransaction(
                account,
                null,
                TransactionType.CREDIT,
                amount,
                newBalance,
                null,
                description,
                now
        );
        AccountTransaction saved = transactionRepository.save(transaction);
        return TransactionResponse.from(saved);
    }

    /**
     * Возвращает операции по одному счёту пользователя, сначала новые.
     * Необязательные фильтры: type (DEBIT/CREDIT), from/to (включительно, ISO-8601 instant в UTC).
     */
    @Transactional(readOnly = true)
    public PageResponse<TransactionResponse> getAccountTransactions(
            UUID userId,
            UUID accountId,
            TransactionType type,
            Instant from,
            Instant to,
            int page,
            int size
    ) {
        if (page < 0) {
            throw ApiException.badRequest("page must be greater than or equal to 0");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw ApiException.badRequest("size must be between 1 and " + MAX_PAGE_SIZE);
        }
        if (from != null && to != null && from.isAfter(to)) {
            throw ApiException.badRequest("from must not be after to");
        }

        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> ApiException.notFound("Account not found"));
        if (!account.getOwner().getId().equals(userId)) {
            throw ApiException.notFound("Account not found");
        }

        Specification<AccountTransaction> spec = (root, query, cb) ->
                cb.equal(root.get("accountId"), accountId);
        if (type != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("type"), type));
        }
        if (from != null) {
            spec = spec.and((root, query, cb) ->
                    cb.greaterThanOrEqualTo(root.<Instant>get("createdAt"), from));
        }
        if (to != null) {
            spec = spec.and((root, query, cb) ->
                    cb.lessThanOrEqualTo(root.<Instant>get("createdAt"), to));
        }

        PageRequest pageRequest = PageRequest.of(
                page,
                size,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))
        );
        Page<AccountTransaction> result = transactionRepository.findAll(spec, pageRequest);
        return PageResponse.from(result, TransactionResponse::from);
    }

    private String generateUniqueAccountNumber() {
        for (int attempt = 0; attempt < MAX_GENERATION_ATTEMPTS; attempt++) {
            StringBuilder number = new StringBuilder(ACCOUNT_NUMBER_LENGTH).append(MOCK_ACCOUNT_PREFIX);
            while (number.length() < ACCOUNT_NUMBER_LENGTH) {
                number.append(secureRandom.nextInt(10));
            }
            String candidate = number.toString();
            if (!accountRepository.existsByAccountNumber(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Could not generate a unique mock account number");
    }
}
