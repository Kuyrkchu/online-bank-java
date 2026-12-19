package com.hackbank;

import com.hackbank.domain.Account;
import com.hackbank.domain.AccountTransaction;
import com.hackbank.domain.Currency;
import com.hackbank.domain.Role;
import com.hackbank.domain.TransactionType;
import com.hackbank.domain.User;
import com.hackbank.dto.TransferRequest;
import com.hackbank.exception.ApiException;
import com.hackbank.repository.AccountRepository;
import com.hackbank.repository.AccountTransactionRepository;
import com.hackbank.repository.UserRepository;
import com.hackbank.service.TransferService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Проверяет, что @Transactional + SELECT ... FOR UPDATE защищают балансы от потерянных обновлений и овердрафта,
 * а блокировка счетов в порядке возрастания id предотвращает deadlock при встречных переводах.
 */
@SpringBootTest
@ActiveProfiles("test")
class TransferConcurrencyTest {

    @Autowired
    private TransferService transferService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private AccountTransactionRepository transactionRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void cleanDatabase() {
        transactionRepository.deleteAll();
        accountRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void concurrentTransfersNeverOverdrawAccountAndKeepLedgerConsistent() throws Exception {
        User alice = createUser("alice@example.com");
        User bob = createUser("bob@example.com");
        Account source = createAccount(alice, "40817000000000000001", "500.00");
        Account target = createAccount(bob, "40817000000000000002", "0.00");

        UUID sourceId = source.getId();
        UUID targetId = target.getId();
        String targetNumber = target.getAccountNumber();
        int threads = 8;

        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<String>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < threads; i++) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    if (!start.await(10, TimeUnit.SECONDS)) {
                        return "NOT_STARTED";
                    }
                    try {
                        transferService.transfer(
                                alice.getId(),
                                new TransferRequest(sourceId, targetNumber, null, new BigDecimal("100.00"),
                                        "Concurrent transfer")
                        );
                        return "OK";
                    } catch (ApiException ex) {
                        return "API_" + ex.getStatus().value() + ":" + ex.getMessage();
                    } catch (Exception ex) {
                        return "ERROR:" + ex.getClass().getSimpleName() + ":" + ex.getMessage();
                    }
                }));
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS), "Worker threads did not start in time");
            start.countDown();

            List<String> results = new ArrayList<>();
            for (Future<String> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }

            long successes = results.stream().filter("OK"::equals).count();
            long insufficient = results.stream().filter("API_422:Insufficient funds"::equals).count();
            assertEquals(5, successes, "Exactly 5 transfers of 100.00 fit into 500.00. Results: " + results);
            assertEquals(threads - 5, insufficient, "Other calls must fail with Insufficient funds. Results: " + results);
        } finally {
            executor.shutdownNow();
        }

        Account sourceAfter = accountRepository.findById(sourceId).orElseThrow();
        Account targetAfter = accountRepository.findById(targetId).orElseThrow();
        assertEquals(0, new BigDecimal("0.00").compareTo(sourceAfter.getBalance()),
                "Source balance must be exactly 0.00, was " + sourceAfter.getBalance());
        assertEquals(0, new BigDecimal("500.00").compareTo(targetAfter.getBalance()),
                "Target balance must be exactly 500.00, was " + targetAfter.getBalance());

        List<AccountTransaction> sourceEntries = transactionRepository.findByAccountId(sourceId);
        List<AccountTransaction> targetEntries = transactionRepository.findByAccountId(targetId);
        assertEquals(5, sourceEntries.size(), "Only successful transfers may produce ledger entries");
        assertEquals(5, targetEntries.size());

        assertTrue(sourceEntries.stream().allMatch(entry ->
                entry.getType() == TransactionType.DEBIT
                        && entry.getAmount().compareTo(new BigDecimal("100.00")) == 0));
        assertTrue(targetEntries.stream().allMatch(entry ->
                entry.getType() == TransactionType.CREDIT
                        && entry.getAmount().compareTo(new BigDecimal("100.00")) == 0));

        Set<UUID> debitOperations = sourceEntries.stream()
                .map(AccountTransaction::getOperationId)
                .collect(Collectors.toCollection(HashSet::new));
        Set<UUID> creditOperations = targetEntries.stream()
                .map(AccountTransaction::getOperationId)
                .collect(Collectors.toCollection(HashSet::new));
        assertEquals(5, debitOperations.size());
        assertEquals(debitOperations, creditOperations, "Every DEBIT leg must have its CREDIT leg");

        BigDecimal totalCredited = targetEntries.stream()
                .map(AccountTransaction::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, new BigDecimal("500.00").compareTo(totalCredited));
    }

    @Test
    void oppositeConcurrentTransfersDoNotDeadlockAndConserveTotalBalance() throws Exception {
        User alice = createUser("alice@example.com");
        User bob = createUser("bob@example.com");
        Account aliceAccount = createAccount(alice, "40817000000000000011", "200.00");
        Account bobAccount = createAccount(bob, "40817000000000000012", "200.00");

        int threads = 10;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<String>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < threads; i++) {
                boolean fromAlice = i % 2 == 0;
                UUID fromId = fromAlice ? aliceAccount.getId() : bobAccount.getId();
                String toNumber = fromAlice ? bobAccount.getAccountNumber() : aliceAccount.getAccountNumber();
                UUID userId = fromAlice ? alice.getId() : bob.getId();
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    if (!start.await(10, TimeUnit.SECONDS)) {
                        return "NOT_STARTED";
                    }
                    try {
                        transferService.transfer(
                                userId,
                                new TransferRequest(fromId, toNumber, null, new BigDecimal("10.00"), "Opposite transfer")
                        );
                        return "OK";
                    } catch (ApiException ex) {
                        return "API_" + ex.getStatus().value() + ":" + ex.getMessage();
                    } catch (Exception ex) {
                        return "ERROR:" + ex.getClass().getSimpleName() + ":" + ex.getMessage();
                    }
                }));
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS), "Worker threads did not start in time");
            start.countDown();

            List<String> results = new ArrayList<>();
            for (Future<String> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }

            assertFalse(results.stream().anyMatch(result -> result.startsWith("ERROR:") || "NOT_STARTED".equals(result)),
                    "No deadlocks or unexpected errors expected. Results: " + results);
            assertEquals(threads, results.stream().filter("OK"::equals).count(), "Results: " + results);
        } finally {
            executor.shutdownNow();
        }

        Account aliceAfter = accountRepository.findById(aliceAccount.getId()).orElseThrow();
        Account bobAfter = accountRepository.findById(bobAccount.getId()).orElseThrow();
        assertEquals(0, new BigDecimal("200.00").compareTo(aliceAfter.getBalance()),
                "Alice sent 5 x 10.00 and received 5 x 10.00, was " + aliceAfter.getBalance());
        assertEquals(0, new BigDecimal("200.00").compareTo(bobAfter.getBalance()),
                "Bob sent 5 x 10.00 and received 5 x 10.00, was " + bobAfter.getBalance());
        assertEquals(20, transactionRepository.count(), "10 transfers x 2 ledger entries");
    }

    private User createUser(String email) {
        return userRepository.saveAndFlush(new User(email, passwordEncoder.encode("StrongPass123!"), Role.USER));
    }

    private Account createAccount(User owner, String accountNumber, String initialBalance) {
        Account account = new Account(owner, accountNumber, Currency.RUB);
        account.setBalance(new BigDecimal(initialBalance));
        return accountRepository.saveAndFlush(account);
    }
}
