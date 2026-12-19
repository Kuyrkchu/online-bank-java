package com.hackbank;

import com.hackbank.domain.Account;
import com.hackbank.domain.AccountTransaction;
import com.hackbank.domain.Currency;
import com.hackbank.domain.Role;
import com.hackbank.domain.TransactionType;
import com.hackbank.domain.User;
import com.hackbank.repository.AccountRepository;
import com.hackbank.repository.AccountTransactionRepository;
import com.hackbank.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "app.seed.enabled=true",
        "spring.datasource.url=jdbc:h2:mem:hackbank-seed-test;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        "app.seed.admin-email=admin@seed.test",
        "app.seed.admin-password=AdminPass123!",
        "app.seed.demo-email=demo@seed.test",
        "app.seed.demo-password=DemoPass123!",
        "app.seed.alice-email=alice@seed.test",
        "app.seed.alice-password=AlicePass123!"
})
@ActiveProfiles("test")
class SeedDataInitializerTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private AccountTransactionRepository transactionRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void seedsAdminDemoUsersAccountsAndInitialCreditHistory() {
        User admin = userRepository.findByEmail("admin@seed.test").orElseThrow();
        User demo = userRepository.findByEmail("demo@seed.test").orElseThrow();
        User alice = userRepository.findByEmail("alice@seed.test").orElseThrow();

        assertEquals(Role.ADMIN, admin.getRole());
        assertEquals(Role.USER, demo.getRole());
        assertEquals(Role.USER, alice.getRole());
        assertFalse(admin.isBlocked());
        assertFalse(demo.isBlocked());
        assertFalse(alice.isBlocked());

        assertTrue(passwordEncoder.matches("AdminPass123!", admin.getPasswordHash()));
        assertTrue(passwordEncoder.matches("DemoPass123!", demo.getPasswordHash()));
        assertTrue(passwordEncoder.matches("AlicePass123!", alice.getPasswordHash()));

        List<Account> demoAccounts = accountRepository.findByOwnerId(demo.getId());
        assertEquals(2, demoAccounts.size());
        Map<Currency, Account> demoByCurrency = demoAccounts.stream()
                .collect(Collectors.toMap(Account::getCurrency, Function.identity()));
        assertMoney("50000.00", demoByCurrency.get(Currency.RUB).getBalance());
        assertMoney("1000.00", demoByCurrency.get(Currency.USD).getBalance());

        List<Account> aliceAccounts = accountRepository.findByOwnerId(alice.getId());
        assertEquals(1, aliceAccounts.size());
        assertEquals(Currency.RUB, aliceAccounts.get(0).getCurrency());
        assertMoney("15000.00", aliceAccounts.get(0).getBalance());

        assertTrue(accountRepository.findByOwnerId(admin.getId()).isEmpty());

        List<AccountTransaction> transactions = transactionRepository.findAll();
        assertEquals(3, transactions.size(), "Each initial balance must be backed by a CREDIT ledger entry");
        assertTrue(transactions.stream().allMatch(tx ->
                tx.getType() == TransactionType.CREDIT
                        && "Initial demo balance".equals(tx.getDescription())
                        && tx.getCounterpartyAccountNumber() == null));
        assertMoney("50000.00", transactions.stream()
                .filter(tx -> tx.getAccountId().equals(demoByCurrency.get(Currency.RUB).getId()))
                .findFirst().orElseThrow().getBalanceAfter());
        assertMoney("1000.00", transactions.stream()
                .filter(tx -> tx.getAccountId().equals(demoByCurrency.get(Currency.USD).getId()))
                .findFirst().orElseThrow().getBalanceAfter());
        assertMoney("15000.00", transactions.stream()
                .filter(tx -> tx.getAccountId().equals(aliceAccounts.get(0).getId()))
                .findFirst().orElseThrow().getBalanceAfter());
    }

    private void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                "Expected " + expected + " but was " + actual);
    }
}
