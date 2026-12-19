package com.hackbank;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HistoryIntegrationTest extends AbstractApiTest {

    @Test
    void historyIsPaginatedAndNewestFirst() throws Exception {
        HistoryFixture fixture = prepareHistory();

        ApiResult firstPage = get(historyPath(fixture, "page=0", "size=2"), fixture.aliceToken());
        assertStatus(firstPage, 200);
        JsonNode page0 = firstPage.body();
        assertEquals(0, page0.get("page").asInt());
        assertEquals(2, page0.get("size").asInt());
        assertEquals(4, page0.get("totalElements").asLong());
        assertEquals(2, page0.get("totalPages").asInt());
        assertTrue(page0.get("first").asBoolean());
        assertFalse(page0.get("last").asBoolean());
        assertEquals(2, page0.get("content").size());

        JsonNode newest = page0.get("content").get(0);
        assertEquals("DEBIT", newest.get("type").asText());
        assertEquals(new BigDecimal("50.00"), newest.get("amount").decimalValue());
        assertEquals(new BigDecimal("550.00"), newest.get("balanceAfter").decimalValue());
        assertEquals("RUB", newest.get("currency").asText());
        assertEquals(fixture.aliceAccountId(), newest.get("accountId").asText());
        assertEquals("Transfer out", newest.get("description").asText());
        assertEquals(fixture.bobAccountNumber(), newest.get("counterpartyAccountNumber").asText());
        assertEquals(fixture.t4(), Instant.parse(newest.get("createdAt").asText()));
        assertFalse(newest.get("operationId").asText().isBlank());
        assertFalse(newest.get("id").asText().isBlank());

        JsonNode third = page0.get("content").get(1);
        assertEquals("CREDIT", third.get("type").asText());
        assertEquals(new BigDecimal("300.00"), third.get("amount").decimalValue());
        assertEquals(new BigDecimal("600.00"), third.get("balanceAfter").decimalValue());
        assertEquals("Top-up 3", third.get("description").asText());
        assertTrue(third.get("counterpartyAccountNumber").isNull());
        assertEquals(fixture.t3(), Instant.parse(third.get("createdAt").asText()));

        ApiResult secondPage = get(historyPath(fixture, "page=1", "size=2"), fixture.aliceToken());
        assertStatus(secondPage, 200);
        JsonNode page1 = secondPage.body();
        assertEquals(1, page1.get("page").asInt());
        assertEquals(2, page1.get("size").asInt());
        assertEquals(4, page1.get("totalElements").asLong());
        assertEquals(2, page1.get("totalPages").asInt());
        assertFalse(page1.get("first").asBoolean());
        assertTrue(page1.get("last").asBoolean());
        assertEquals(2, page1.get("content").size());

        JsonNode second = page1.get("content").get(0);
        assertEquals("CREDIT", second.get("type").asText());
        assertEquals(new BigDecimal("200.00"), second.get("amount").decimalValue());
        assertEquals(new BigDecimal("300.00"), second.get("balanceAfter").decimalValue());
        assertEquals("Top-up 2", second.get("description").asText());
        assertEquals(fixture.t2(), Instant.parse(second.get("createdAt").asText()));

        JsonNode oldest = page1.get("content").get(1);
        assertEquals("CREDIT", oldest.get("type").asText());
        assertEquals(new BigDecimal("100.00"), oldest.get("amount").decimalValue());
        assertEquals(new BigDecimal("100.00"), oldest.get("balanceAfter").decimalValue());
        assertEquals("Top-up 1", oldest.get("description").asText());
        assertEquals(fixture.t1(), Instant.parse(oldest.get("createdAt").asText()));
    }

    @Test
    void historyFiltersByType() throws Exception {
        HistoryFixture fixture = prepareHistory();

        ApiResult debitResult = get(historyPath(fixture, "type=DEBIT", "size=10"), fixture.aliceToken());
        assertStatus(debitResult, 200);
        JsonNode debits = debitResult.body();
        assertEquals(1, debits.get("totalElements").asLong());
        assertEquals(1, debits.get("totalPages").asInt());
        assertEquals(1, debits.get("content").size());
        JsonNode debit = debits.get("content").get(0);
        assertEquals("DEBIT", debit.get("type").asText());
        assertEquals(new BigDecimal("50.00"), debit.get("amount").decimalValue());
        assertEquals(new BigDecimal("550.00"), debit.get("balanceAfter").decimalValue());
        assertEquals("Transfer out", debit.get("description").asText());
        assertEquals(fixture.bobAccountNumber(), debit.get("counterpartyAccountNumber").asText());
        assertEquals(fixture.t4(), Instant.parse(debit.get("createdAt").asText()));

        ApiResult creditResult = get(historyPath(fixture, "type=CREDIT", "size=10"), fixture.aliceToken());
        assertStatus(creditResult, 200);
        JsonNode credits = creditResult.body();
        assertEquals(3, credits.get("totalElements").asLong());
        assertEquals(1, credits.get("totalPages").asInt());
        JsonNode creditContent = credits.get("content");
        assertEquals(3, creditContent.size());
        assertEquals(new BigDecimal("300.00"), creditContent.get(0).get("amount").decimalValue());
        assertEquals("Top-up 3", creditContent.get(0).get("description").asText());
        assertEquals(new BigDecimal("200.00"), creditContent.get(1).get("amount").decimalValue());
        assertEquals("Top-up 2", creditContent.get(1).get("description").asText());
        assertEquals(new BigDecimal("100.00"), creditContent.get(2).get("amount").decimalValue());
        assertEquals("Top-up 1", creditContent.get(2).get("description").asText());
        for (JsonNode entry : creditContent) {
            assertEquals("CREDIT", entry.get("type").asText());
            assertTrue(entry.get("counterpartyAccountNumber").isNull());
        }

        ApiResult invalidType = get(historyPath(fixture, "type=HOLD"), fixture.aliceToken());
        assertStatus(invalidType, 400);
        assertEquals("INVALID_REQUEST", invalidType.body().get("code").asText());
    }

    @Test
    void historyFiltersByInclusiveDateRangeAloneAndCombinedWithType() throws Exception {
        HistoryFixture fixture = prepareHistory();

        ApiResult middleRange = get(historyPath(
                fixture, "from=" + encode(fixture.t2()), "to=" + encode(fixture.t3()), "size=10"
        ), fixture.aliceToken());
        assertStatus(middleRange, 200);
        assertEquals(2, middleRange.body().get("totalElements").asLong());
        assertEquals(fixture.t3(), Instant.parse(middleRange.body().get("content").get(0).get("createdAt").asText()));
        assertEquals(fixture.t2(), Instant.parse(middleRange.body().get("content").get(1).get("createdAt").asText()));

        ApiResult upToSecond = get(historyPath(
                fixture, "to=" + encode(fixture.t2()), "size=10"
        ), fixture.aliceToken());
        assertStatus(upToSecond, 200);
        assertEquals(2, upToSecond.body().get("totalElements").asLong());
        assertEquals("Top-up 2", upToSecond.body().get("content").get(0).get("description").asText());
        assertEquals("Top-up 1", upToSecond.body().get("content").get(1).get("description").asText());

        ApiResult fromThird = get(historyPath(
                fixture, "from=" + encode(fixture.t3()), "size=10"
        ), fixture.aliceToken());
        assertStatus(fromThird, 200);
        assertEquals(2, fromThird.body().get("totalElements").asLong());
        assertEquals("DEBIT", fromThird.body().get("content").get(0).get("type").asText());
        assertEquals(fixture.t4(), Instant.parse(fromThird.body().get("content").get(0).get("createdAt").asText()));
        assertEquals(fixture.t3(), Instant.parse(fromThird.body().get("content").get(1).get("createdAt").asText()));

        ApiResult creditInRange = get(historyPath(
                fixture, "type=CREDIT", "from=" + encode(fixture.t2()), "to=" + encode(fixture.t3()), "size=10"
        ), fixture.aliceToken());
        assertStatus(creditInRange, 200);
        assertEquals(2, creditInRange.body().get("totalElements").asLong());
        assertEquals("Top-up 3", creditInRange.body().get("content").get(0).get("description").asText());
        assertEquals("Top-up 2", creditInRange.body().get("content").get(1).get("description").asText());

        ApiResult debitInRange = get(historyPath(
                fixture, "type=DEBIT", "from=" + encode(fixture.t3()), "to=" + encode(fixture.t4()), "size=10"
        ), fixture.aliceToken());
        assertStatus(debitInRange, 200);
        assertEquals(1, debitInRange.body().get("totalElements").asLong());
        assertEquals("Transfer out", debitInRange.body().get("content").get(0).get("description").asText());

        ApiResult futureRange = get(historyPath(
                fixture, "from=" + encode(fixture.t4().plusMillis(1)), "size=10"
        ), fixture.aliceToken());
        assertStatus(futureRange, 200);
        assertEquals(0, futureRange.body().get("totalElements").asLong());
        assertEquals(0, futureRange.body().get("content").size());

        ApiResult beforeHistory = get(historyPath(
                fixture, "to=" + encode(fixture.t1().minusMillis(1)), "size=10"
        ), fixture.aliceToken());
        assertStatus(beforeHistory, 200);
        assertEquals(0, beforeHistory.body().get("totalElements").asLong());
    }

    @Test
    void historyRejectsForeignAndUnknownAccountsAndInvalidQuery() throws Exception {
        HistoryFixture fixture = prepareHistory();

        ApiResult aliceHistoryAsBob = get(
                "/api/v1/accounts/" + fixture.aliceAccountId() + "/transactions", fixture.bobToken()
        );
        assertStatus(aliceHistoryAsBob, 404);
        assertEquals("NOT_FOUND", aliceHistoryAsBob.body().get("code").asText());

        ApiResult bobHistoryAsAlice = get(
                "/api/v1/accounts/" + fixture.bobAccountId() + "/transactions", fixture.aliceToken()
        );
        assertStatus(bobHistoryAsAlice, 404);

        ApiResult unknownAccount = get(
                "/api/v1/accounts/" + UUID.randomUUID() + "/transactions", fixture.aliceToken()
        );
        assertStatus(unknownAccount, 404);

        ApiResult anonymous = get(
                "/api/v1/accounts/" + fixture.aliceAccountId() + "/transactions", null
        );
        assertStatus(anonymous, 401);

        assertStatus(get(historyPath(fixture, "size=0"), fixture.aliceToken()), 400);
        assertStatus(get(historyPath(fixture, "size=101"), fixture.aliceToken()), 400);
        assertStatus(get(historyPath(fixture, "page=-1"), fixture.aliceToken()), 400);

        ApiResult reversedRange = get(historyPath(
                fixture, "from=" + encode(fixture.t4()), "to=" + encode(fixture.t1())
        ), fixture.aliceToken());
        assertStatus(reversedRange, 400);
        assertEquals("BAD_REQUEST", reversedRange.body().get("code").asText());

        ApiResult malformedDate = get(historyPath(fixture, "from=not-a-date"), fixture.aliceToken());
        assertStatus(malformedDate, 400);
        assertEquals("INVALID_REQUEST", malformedDate.body().get("code").asText());

        ApiResult malformedAccountId = get("/api/v1/accounts/not-a-uuid/transactions", fixture.aliceToken());
        assertStatus(malformedAccountId, 400);
        assertEquals("INVALID_REQUEST", malformedAccountId.body().get("code").asText());
    }

    private HistoryFixture prepareHistory() throws Exception {
        String alice = registerAndGetToken("alice@example.com", PASSWORD);
        String bob = registerAndGetToken("bob@example.com", PASSWORD);
        JsonNode aliceAccount = createAccount(alice, "RUB");
        JsonNode bobAccount = createAccount(bob, "RUB");
        String aliceAccountId = aliceAccount.get("id").asText();
        String bobAccountNumber = bobAccount.get("accountNumber").asText();

        JsonNode topUp1 = topUp(alice, aliceAccountId, "100.00", "Top-up 1");
        Thread.sleep(15);
        JsonNode topUp2 = topUp(alice, aliceAccountId, "200.00", "Top-up 2");
        Thread.sleep(15);
        JsonNode topUp3 = topUp(alice, aliceAccountId, "300.00", "Top-up 3");
        Thread.sleep(15);
        ApiResult transfer = transfer(alice, transferBody(
                aliceAccountId, bobAccountNumber, null, "50.00", "Transfer out"
        ));
        assertStatus(transfer, 201);

        return new HistoryFixture(
                alice,
                bob,
                aliceAccountId,
                bobAccount.get("id").asText(),
                bobAccountNumber,
                Instant.parse(topUp1.get("createdAt").asText()),
                Instant.parse(topUp2.get("createdAt").asText()),
                Instant.parse(topUp3.get("createdAt").asText()),
                Instant.parse(transfer.body().get("createdAt").asText())
        );
    }

    private String historyPath(HistoryFixture fixture, String... queryParts) {
        String path = "/api/v1/accounts/" + fixture.aliceAccountId() + "/transactions";
        return queryParts.length == 0 ? path : path + "?" + String.join("&", queryParts);
    }

    private String encode(Instant instant) {
        // Instant.toString() содержит только безопасные для query символы (буквы, цифры, '-', ':', '.', 'Z').
        // MockMvc не декодирует percent-encoding в query-параметрах, переданных прямо в пути запроса.
        return instant.toString();
    }

    private record HistoryFixture(
            String aliceToken,
            String bobToken,
            String aliceAccountId,
            String bobAccountId,
            String bobAccountNumber,
            Instant t1,
            Instant t2,
            Instant t3,
            Instant t4
    ) {
    }
}
