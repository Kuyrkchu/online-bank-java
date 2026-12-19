package com.hackbank;

import com.fasterxml.jackson.databind.JsonNode;
import com.hackbank.domain.AccountTransaction;
import com.hackbank.domain.TransactionType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AccountAndTransferIntegrationTest extends AbstractApiTest {

    @Test
    void accountsCanBeOpenedInSupportedCurrenciesAndListedOnlyForOwner() throws Exception {
        String alice = registerAndGetToken("alice@example.com", PASSWORD);
        String bob = registerAndGetToken("bob@example.com", PASSWORD);

        JsonNode rub = createAccount(alice, "RUB");
        JsonNode usd = createAccount(alice, "USD");
        JsonNode eur = createAccount(alice, "EUR");

        for (JsonNode account : List.of(rub, usd, eur)) {
            assertFalse(account.get("id").asText().isBlank());
            assertTrue(account.get("accountNumber").asText().matches("\\d{20}"));
            assertTrue(account.get("accountNumber").asText().startsWith("40817"));
            assertEquals(new BigDecimal("0.00"), account.get("balance").decimalValue());
            assertNotNull(account.get("createdAt").asText());
        }
        assertEquals("RUB", rub.get("currency").asText());
        assertEquals("USD", usd.get("currency").asText());
        assertEquals("EUR", eur.get("currency").asText());

        Set<String> numbers = new HashSet<>();
        numbers.add(number(rub));
        numbers.add(number(usd));
        numbers.add(number(eur));
        assertEquals(3, numbers.size(), "Account numbers must be unique");

        ApiResult aliceAccounts = get("/api/v1/accounts", alice);
        assertStatus(aliceAccounts, 200);
        assertEquals(3, aliceAccounts.body().size());
        Set<String> currencies = new HashSet<>();
        aliceAccounts.body().forEach(node -> currencies.add(node.get("currency").asText()));
        assertEquals(Set.of("RUB", "USD", "EUR"), currencies);

        ApiResult bobAccounts = get("/api/v1/accounts", bob);
        assertStatus(bobAccounts, 200);
        assertEquals(0, bobAccounts.body().size());

        ApiResult invalidCurrency = post("/api/v1/accounts", alice, Map.of("currency", "GBP"));
        assertStatus(invalidCurrency, 400);
        assertEquals("INVALID_REQUEST", invalidCurrency.body().get("code").asText());

        ApiResult missingCurrency = post("/api/v1/accounts", alice, Map.of());
        assertStatus(missingCurrency, 400);
        assertEquals("VALIDATION_ERROR", missingCurrency.body().get("code").asText());
        assertTrue(missingCurrency.body().get("fieldErrors").has("currency"));

        ApiResult anonymous = get("/api/v1/accounts", null);
        assertStatus(anonymous, 401);
    }

    @Test
    void topUpCreditsAccountAndRecordsCreditEntry() throws Exception {
        String alice = registerAndGetToken("alice@example.com", PASSWORD);
        JsonNode account = createAccount(alice, "RUB");
        String accountId = id(account);

        JsonNode first = topUp(alice, accountId, "2500.50", "Cash at mock ATM");

        assertEquals("CREDIT", first.get("type").asText());
        assertEquals(new BigDecimal("2500.50"), first.get("amount").decimalValue());
        assertEquals("RUB", first.get("currency").asText());
        assertEquals(new BigDecimal("2500.50"), first.get("balanceAfter").decimalValue());
        assertEquals(accountId, first.get("accountId").asText());
        assertEquals("Cash at mock ATM", first.get("description").asText());
        assertFalse(first.get("id").asText().isBlank());
        assertFalse(first.get("operationId").asText().isBlank());
        assertNotNull(first.get("createdAt").asText());
        assertTrue(first.get("counterpartyAccountNumber").isNull());

        assertEquals(new BigDecimal("2500.50"), currentBalance(alice, accountId));

        JsonNode second = topUp(alice, accountId, "0.50");
        assertEquals(new BigDecimal("2501.00"), second.get("balanceAfter").decimalValue());
        assertEquals("Mock top-up", second.get("description").asText());
        assertEquals(new BigDecimal("2501.00"), currentBalance(alice, accountId));
    }

    @Test
    void topUpRejectsInvalidAmountsAndForeignAccounts() throws Exception {
        String alice = registerAndGetToken("alice@example.com", PASSWORD);
        String bob = registerAndGetToken("bob@example.com", PASSWORD);
        JsonNode aliceAccount = createAccount(alice, "RUB");
        String accountId = id(aliceAccount);

        for (String invalidAmount : List.of("0", "-10.00", "10.001")) {
            ApiResult result = post("/api/v1/accounts/" + accountId + "/top-up", alice,
                    Map.of("amount", new BigDecimal(invalidAmount)));
            assertStatus(result, 400);
            assertEquals("VALIDATION_ERROR", result.body().get("code").asText(), "amount=" + invalidAmount);
        }

        ApiResult missingAmount = post("/api/v1/accounts/" + accountId + "/top-up", alice, Map.of());
        assertStatus(missingAmount, 400);
        assertTrue(missingAmount.body().get("fieldErrors").has("amount"));

        ApiResult foreignTopUp = post("/api/v1/accounts/" + accountId + "/top-up", bob,
                Map.of("amount", new BigDecimal("100.00")));
        assertStatus(foreignTopUp, 404);
        assertEquals("NOT_FOUND", foreignTopUp.body().get("code").asText());

        ApiResult unknownAccount = post("/api/v1/accounts/" + UUID.randomUUID() + "/top-up", alice,
                Map.of("amount", new BigDecimal("100.00")));
        assertStatus(unknownAccount, 404);

        assertEquals(new BigDecimal("0.00"), currentBalance(alice, accountId));
        assertEquals(0, transactionRepository.count());
    }

    @Test
    void transferBetweenOwnAccountsByAccountNumber() throws Exception {
        String alice = registerAndGetToken("alice@example.com", PASSWORD);
        JsonNode first = createAccount(alice, "RUB");
        JsonNode second = createAccount(alice, "RUB");
        topUp(alice, id(first), "1000.00");

        ApiResult result = transfer(alice, transferBody(
                id(first), number(second), null, "250.25", "Savings"
        ));

        assertStatus(result, 201);
        JsonNode body = result.body();
        String operationId = body.get("operationId").asText();
        assertFalse(operationId.isBlank());
        assertEquals("RUB", body.get("currency").asText());
        assertEquals(new BigDecimal("250.25"), body.get("amount").decimalValue());
        assertEquals("Savings", body.get("description").asText());
        assertEquals(id(first), body.get("fromAccount").get("id").asText());
        assertEquals(new BigDecimal("749.75"), body.get("fromAccount").get("balance").decimalValue());
        assertEquals(id(second), body.get("toAccount").get("id").asText());
        assertEquals(new BigDecimal("250.25"), body.get("toAccount").get("balance").decimalValue());
        assertEquals(new BigDecimal("749.75"), currentBalance(alice, id(first)));
        assertEquals(new BigDecimal("250.25"), currentBalance(alice, id(second)));

        List<AccountTransaction> entries = transactionRepository.findByOperationId(UUID.fromString(operationId));
        assertEquals(2, entries.size(), "A transfer must create exactly one DEBIT and one CREDIT entry");
        AccountTransaction debit = entries.stream()
                .filter(entry -> entry.getType() == TransactionType.DEBIT)
                .findFirst().orElseThrow();
        AccountTransaction credit = entries.stream()
                .filter(entry -> entry.getType() == TransactionType.CREDIT)
                .findFirst().orElseThrow();

        assertEquals(UUID.fromString(id(first)), debit.getAccountId());
        assertEquals(new BigDecimal("250.25"), debit.getAmount());
        assertEquals(new BigDecimal("749.75"), debit.getBalanceAfter());
        assertEquals(number(second), debit.getCounterpartyAccountNumber());
        assertEquals("Savings", debit.getDescription());
        assertEquals("RUB", debit.getCurrency().name());

        assertEquals(UUID.fromString(id(second)), credit.getAccountId());
        assertEquals(new BigDecimal("250.25"), credit.getAmount());
        assertEquals(new BigDecimal("250.25"), credit.getBalanceAfter());
        assertEquals(number(first), credit.getCounterpartyAccountNumber());
        assertEquals("Savings", credit.getDescription());

        Instant responseTime = Instant.parse(body.get("createdAt").asText());
        assertEquals(responseTime, debit.getCreatedAt());
        assertEquals(responseTime, credit.getCreatedAt());
        assertEquals(3, transactionRepository.count(), "1 top-up + 2 transfer legs");
    }

    @Test
    void transferToAnotherUserByAccountNumberAndByEmail() throws Exception {
        String alice = registerAndGetToken("alice@example.com", PASSWORD);
        String bob = registerAndGetToken("bob@example.com", PASSWORD);
        JsonNode aliceAccount = createAccount(alice, "RUB");
        topUp(alice, id(aliceAccount), "1000.00");
        JsonNode bobAccount = createAccount(bob, "RUB");

        ApiResult byNumber = transfer(alice, transferBody(
                id(aliceAccount), number(bobAccount), null, "300.00", "Rent"
        ));
        assertStatus(byNumber, 201);
        assertEquals(new BigDecimal("700.00"), byNumber.body().get("fromAccount").get("balance").decimalValue());
        assertEquals(new BigDecimal("300.00"), byNumber.body().get("toAccount").get("balance").decimalValue());

        Thread.sleep(10);
        ApiResult byEmail = transfer(alice, transferBody(
                id(aliceAccount), null, "BOB@Example.com", "200.50", "Dinner"
        ));
        assertStatus(byEmail, 201);
        assertEquals(new BigDecimal("499.50"), byEmail.body().get("fromAccount").get("balance").decimalValue());
        assertEquals(new BigDecimal("500.50"), byEmail.body().get("toAccount").get("balance").decimalValue());
        assertEquals(id(bobAccount), byEmail.body().get("toAccount").get("id").asText());

        assertEquals(new BigDecimal("499.50"), currentBalance(alice, id(aliceAccount)));
        assertEquals(new BigDecimal("500.50"), currentBalance(bob, id(bobAccount)));

        ApiResult bobCreditHistory = get(
                "/api/v1/accounts/" + id(bobAccount) + "/transactions?type=CREDIT&size=10", bob
        );
        assertStatus(bobCreditHistory, 200);
        JsonNode bobContent = bobCreditHistory.body().get("content");
        assertEquals(2, bobContent.size());
        assertEquals("CREDIT", bobContent.get(0).get("type").asText());
        assertEquals(new BigDecimal("200.50"), bobContent.get(0).get("amount").decimalValue());
        assertEquals(new BigDecimal("500.50"), bobContent.get(0).get("balanceAfter").decimalValue());
        assertEquals(number(aliceAccount), bobContent.get(0).get("counterpartyAccountNumber").asText());
        assertEquals(new BigDecimal("300.00"), bobContent.get(1).get("amount").decimalValue());
        assertEquals(new BigDecimal("300.00"), bobContent.get(1).get("balanceAfter").decimalValue());
        assertEquals(number(aliceAccount), bobContent.get(1).get("counterpartyAccountNumber").asText());

        ApiResult aliceDebitHistory = get(
                "/api/v1/accounts/" + id(aliceAccount) + "/transactions?type=DEBIT&size=10", alice
        );
        assertStatus(aliceDebitHistory, 200);
        JsonNode aliceContent = aliceDebitHistory.body().get("content");
        assertEquals(2, aliceContent.size());
        assertEquals(new BigDecimal("200.50"), aliceContent.get(0).get("amount").decimalValue());
        assertEquals(new BigDecimal("499.50"), aliceContent.get(0).get("balanceAfter").decimalValue());
        assertEquals(number(bobAccount), aliceContent.get(0).get("counterpartyAccountNumber").asText());
        assertEquals(new BigDecimal("300.00"), aliceContent.get(1).get("amount").decimalValue());
        assertEquals(new BigDecimal("700.00"), aliceContent.get(1).get("balanceAfter").decimalValue());
    }

    @Test
    void emailTransferResolvesOwnSecondAccountAndReportsAmbiguity() throws Exception {
        String alice = registerAndGetToken("alice@example.com", PASSWORD);
        JsonNode first = createAccount(alice, "RUB");
        JsonNode second = createAccount(alice, "RUB");
        topUp(alice, id(first), "1000.00");

        ApiResult ownByEmail = transfer(alice, transferBody(
                id(first), null, "ALICE@example.com", "100.00", "To my savings"
        ));

        assertStatus(ownByEmail, 201);
        assertEquals(id(second), ownByEmail.body().get("toAccount").get("id").asText());
        assertEquals(new BigDecimal("900.00"), ownByEmail.body().get("fromAccount").get("balance").decimalValue());
        assertEquals(new BigDecimal("100.00"), ownByEmail.body().get("toAccount").get("balance").decimalValue());

        String bob = registerAndGetToken("bob@example.com", PASSWORD);
        JsonNode bobFirst = createAccount(bob, "RUB");
        JsonNode bobSecond = createAccount(bob, "RUB");

        ApiResult ambiguous = transfer(alice, transferBody(
                id(first), null, "bob@example.com", "50.00", null
        ));
        assertStatus(ambiguous, 409);
        assertEquals("CONFLICT", ambiguous.body().get("code").asText());
        assertTrue(ambiguous.body().get("message").asText().contains("multiple RUB accounts"));
        assertTrue(ambiguous.body().get("message").asText().contains("toAccountNumber"));
        assertEquals(new BigDecimal("900.00"), currentBalance(alice, id(first)));
        assertEquals(new BigDecimal("0.00"), currentBalance(bob, id(bobFirst)));
        assertEquals(new BigDecimal("0.00"), currentBalance(bob, id(bobSecond)));

        ApiResult byNumber = transfer(alice, transferBody(
                id(first), number(bobSecond), null, "50.00", null
        ));
        assertStatus(byNumber, 201);
        assertEquals(id(bobSecond), byNumber.body().get("toAccount").get("id").asText());
        assertEquals(new BigDecimal("850.00"), currentBalance(alice, id(first)));
        assertEquals(new BigDecimal("50.00"), currentBalance(bob, id(bobSecond)));
    }

    @Test
    void emailTransferRejectsUnknownRecipientAndMissingCurrencyAccount() throws Exception {
        String alice = registerAndGetToken("alice@example.com", PASSWORD);
        JsonNode aliceRub = createAccount(alice, "RUB");
        topUp(alice, id(aliceRub), "100.00");

        ApiResult unknownRecipient = transfer(alice, transferBody(
                id(aliceRub), null, "nobody@example.com", "10.00", null
        ));
        assertStatus(unknownRecipient, 404);
        assertEquals("NOT_FOUND", unknownRecipient.body().get("code").asText());
        assertEquals("Recipient not found", unknownRecipient.body().get("message").asText());

        ApiResult selfWithoutOtherRub = transfer(alice, transferBody(
                id(aliceRub), null, "alice@example.com", "10.00", null
        ));
        assertStatus(selfWithoutOtherRub, 422);
        assertEquals("Recipient has no RUB account available for this transfer",
                selfWithoutOtherRub.body().get("message").asText());

        String carol = registerAndGetToken("carol@example.com", PASSWORD);
        JsonNode carolUsd = createAccount(carol, "USD");

        ApiResult noRubAccount = transfer(alice, transferBody(
                id(aliceRub), null, "carol@example.com", "10.00", null
        ));
        assertStatus(noRubAccount, 422);
        assertEquals("UNPROCESSABLE_ENTITY", noRubAccount.body().get("code").asText());
        assertEquals("Recipient has no RUB account available for this transfer",
                noRubAccount.body().get("message").asText());
        assertEquals(new BigDecimal("100.00"), currentBalance(alice, id(aliceRub)));
        assertEquals(new BigDecimal("0.00"), currentBalance(carol, id(carolUsd)));
        assertEquals(1, transactionRepository.count(), "Only the initial top-up must exist");
    }

    @Test
    void transferRejectsInsufficientFundsAndKeepsBalancesUnchanged() throws Exception {
        String alice = registerAndGetToken("alice@example.com", PASSWORD);
        String bob = registerAndGetToken("bob@example.com", PASSWORD);
        JsonNode aliceAccount = createAccount(alice, "RUB");
        JsonNode bobAccount = createAccount(bob, "RUB");
        topUp(alice, id(aliceAccount), "100.00");

        ApiResult failed = transfer(alice, transferBody(
                id(aliceAccount), number(bobAccount), null, "100.01", "Too much"
        ));

        assertStatus(failed, 422);
        assertEquals("UNPROCESSABLE_ENTITY", failed.body().get("code").asText());
        assertEquals("Insufficient funds", failed.body().get("message").asText());
        assertEquals(new BigDecimal("100.00"), currentBalance(alice, id(aliceAccount)));
        assertEquals(new BigDecimal("0.00"), currentBalance(bob, id(bobAccount)));
        assertEquals(1, transactionRepository.count(), "Failed transfer must not leave ledger entries");
        ApiResult bobHistory = get("/api/v1/accounts/" + id(bobAccount) + "/transactions", bob);
        assertStatus(bobHistory, 200);
        assertEquals(0, bobHistory.body().get("totalElements").asLong());

        Thread.sleep(10);
        ApiResult exactBalance = transfer(alice, transferBody(
                id(aliceAccount), number(bobAccount), null, "100.00", "Everything"
        ));
        assertStatus(exactBalance, 201);
        assertEquals(new BigDecimal("0.00"), currentBalance(alice, id(aliceAccount)));
        assertEquals(new BigDecimal("100.00"), currentBalance(bob, id(bobAccount)));
        assertEquals(3, transactionRepository.count(), "1 top-up + 2 transfer legs");
    }

    @Test
    void crossCurrencyTransfersAreRejectedWithoutBalanceChanges() throws Exception {
        String alice = registerAndGetToken("alice@example.com", PASSWORD);
        JsonNode rub = createAccount(alice, "RUB");
        JsonNode usd = createAccount(alice, "USD");
        JsonNode secondRub = createAccount(alice, "RUB");
        topUp(alice, id(rub), "100.00");
        topUp(alice, id(usd), "50.00");

        ApiResult rubToUsd = transfer(alice, transferBody(
                id(rub), number(usd), null, "10.00", null
        ));
        assertStatus(rubToUsd, 422);
        assertTrue(rubToUsd.body().get("message").asText().contains("Cross-currency transfers are not supported"));
        assertTrue(rubToUsd.body().get("message").asText().contains("RUB"));

        ApiResult usdToRub = transfer(alice, transferBody(
                id(usd), number(secondRub), null, "10.00", null
        ));
        assertStatus(usdToRub, 422);
        assertTrue(usdToRub.body().get("message").asText().contains("Cross-currency transfers are not supported"));
        assertTrue(usdToRub.body().get("message").asText().contains("USD"));

        assertEquals(new BigDecimal("100.00"), currentBalance(alice, id(rub)));
        assertEquals(new BigDecimal("50.00"), currentBalance(alice, id(usd)));
        assertEquals(new BigDecimal("0.00"), currentBalance(alice, id(secondRub)));
        assertEquals(2, transactionRepository.count(), "Only the two initial top-ups must exist");
    }

    @Test
    void transferValidatesTargetsOwnershipAndAmounts() throws Exception {
        String alice = registerAndGetToken("alice@example.com", PASSWORD);
        String bob = registerAndGetToken("bob@example.com", PASSWORD);
        JsonNode aliceAccount = createAccount(alice, "RUB");
        JsonNode bobAccount = createAccount(bob, "RUB");
        topUp(alice, id(aliceAccount), "100.00");

        ApiResult bothTargets = transfer(alice, transferBody(
                id(aliceAccount), number(bobAccount), "bob@example.com", "10.00", null
        ));
        assertStatus(bothTargets, 400);
        assertEquals("Provide exactly one of toAccountNumber or toEmail", bothTargets.body().get("message").asText());

        ApiResult noTarget = transfer(alice, transferBody(id(aliceAccount), null, null, "10.00", null));
        assertStatus(noTarget, 400);
        assertEquals("Provide exactly one of toAccountNumber or toEmail", noTarget.body().get("message").asText());

        ApiResult sameAccount = transfer(alice, transferBody(
                id(aliceAccount), number(aliceAccount), null, "10.00", null
        ));
        assertStatus(sameAccount, 400);
        assertEquals("Cannot transfer to the same account", sameAccount.body().get("message").asText());

        ApiResult foreignSource = transfer(alice, transferBody(
                id(bobAccount), number(aliceAccount), null, "10.00", null
        ));
        assertStatus(foreignSource, 404);
        assertEquals("NOT_FOUND", foreignSource.body().get("code").asText());

        ApiResult unknownNumber = transfer(alice, transferBody(
                id(aliceAccount), "40817999999999999999", null, "10.00", null
        ));
        assertStatus(unknownNumber, 404);
        assertEquals("Recipient account not found", unknownNumber.body().get("message").asText());

        ApiResult unknownEmail = transfer(alice, transferBody(
                id(aliceAccount), null, "nobody@example.com", "10.00", null
        ));
        assertStatus(unknownEmail, 404);
        assertEquals("Recipient not found", unknownEmail.body().get("message").asText());

        ApiResult malformedNumber = transfer(alice, transferBody(
                id(aliceAccount), "123", null, "10.00", null
        ));
        assertStatus(malformedNumber, 400);
        assertEquals("VALIDATION_ERROR", malformedNumber.body().get("code").asText());
        assertTrue(malformedNumber.body().get("fieldErrors").has("toAccountNumber"));

        for (String invalidAmount : List.of("0", "-1.00", "10.001")) {
            ApiResult result = transfer(alice, transferBody(
                    id(aliceAccount), number(bobAccount), null, invalidAmount, null
            ));
            assertStatus(result, 400);
            assertEquals("VALIDATION_ERROR", result.body().get("code").asText(), "amount=" + invalidAmount);
        }

        ApiResult missingSource = transfer(alice, Map.of(
                "toAccountNumber", number(bobAccount),
                "amount", new BigDecimal("10.00")
        ));
        assertStatus(missingSource, 400);
        assertEquals("VALIDATION_ERROR", missingSource.body().get("code").asText());
        assertTrue(missingSource.body().get("fieldErrors").has("fromAccountId"));

        ApiResult malformedSourceId = transfer(alice, Map.of(
                "fromAccountId", "not-a-uuid",
                "toAccountNumber", number(bobAccount),
                "amount", new BigDecimal("10.00")
        ));
        assertStatus(malformedSourceId, 400);
        assertEquals("INVALID_REQUEST", malformedSourceId.body().get("code").asText());

        assertEquals(new BigDecimal("100.00"), currentBalance(alice, id(aliceAccount)));
        assertEquals(new BigDecimal("0.00"), currentBalance(bob, id(bobAccount)));
        assertEquals(1, transactionRepository.count(), "Only the initial top-up must exist");
    }

    @Test
    void transferToBlockedRecipientIsRejectedUntilUnblocked() throws Exception {
        createAdminDirectly("admin@bank.local", "AdminPass123!");
        String adminToken = loginAndGetToken("admin@bank.local", "AdminPass123!");

        String alice = registerAndGetToken("alice@example.com", PASSWORD);
        ApiResult bobRegistration = registerUser("bob@example.com", PASSWORD);
        assertStatus(bobRegistration, 201);
        String bobToken = bobRegistration.body().get("token").asText();
        String bobId = bobRegistration.body().get("user").get("id").asText();

        JsonNode aliceAccount = createAccount(alice, "RUB");
        JsonNode bobAccount = createAccount(bobToken, "RUB");
        topUp(alice, id(aliceAccount), "100.00");

        assertStatus(patch("/api/v1/admin/users/" + bobId + "/block", adminToken, null), 200);

        ApiResult toBlocked = transfer(alice, transferBody(
                id(aliceAccount), number(bobAccount), null, "10.00", null
        ));
        assertStatus(toBlocked, 422);
        assertEquals("Recipient is blocked", toBlocked.body().get("message").asText());
        assertEquals(new BigDecimal("100.00"), currentBalance(alice, id(aliceAccount)));
        // Боб заблокирован, поэтому его токен отклоняется: проверяем откатившийся баланс получателя напрямую в БД.
        assertEquals(new BigDecimal("0.00"), accountRepository.findById(UUID.fromString(id(bobAccount)))
                .orElseThrow().getBalance());
        assertEquals(1, transactionRepository.count());

        assertStatus(patch("/api/v1/admin/users/" + bobId + "/unblock", adminToken, null), 200);

        ApiResult afterUnblock = transfer(alice, transferBody(
                id(aliceAccount), number(bobAccount), null, "10.00", null
        ));
        assertStatus(afterUnblock, 201);
        assertEquals(new BigDecimal("90.00"), currentBalance(alice, id(aliceAccount)));
        assertEquals(new BigDecimal("10.00"), currentBalance(bobToken, id(bobAccount)));
        assertNotEquals(id(aliceAccount), id(bobAccount));
    }

    private String id(JsonNode account) {
        return account.get("id").asText();
    }

    private String number(JsonNode account) {
        return account.get("accountNumber").asText();
    }

    private BigDecimal currentBalance(String token, String accountId) throws Exception {
        ApiResult result = get("/api/v1/accounts", token);
        assertStatus(result, 200);
        for (JsonNode account : result.body()) {
            if (accountId.equals(account.get("id").asText())) {
                return account.get("balance").decimalValue();
            }
        }
        throw new AssertionError("Account not found in list: " + accountId);
    }
}
