package com.hackbank.service;

import com.hackbank.exception.ApiException;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Общие денежные правила для всех сервисов: положительные суммы, не более 2 знаков после запятой,
 * без молчаливого округления и лимиты баланса, помещающиеся в DECIMAL(19, 2).
 */
final class Money {

    static final int SCALE = 2;
    static final BigDecimal MIN_AMOUNT = new BigDecimal("0.01");
    static final BigDecimal MAX_AMOUNT = new BigDecimal("999999999999999.99");
    static final BigDecimal MAX_BALANCE = new BigDecimal("9999999999999999.99");
    private static final int MAX_DESCRIPTION_LENGTH = 255;

    private Money() {
    }

    static BigDecimal requirePositiveAmount(BigDecimal rawAmount) {
        if (rawAmount == null) {
            throw ApiException.badRequest("amount must not be null");
        }
        BigDecimal amount;
        try {
            amount = rawAmount.setScale(SCALE, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException ex) {
            throw ApiException.badRequest("amount must have at most 2 decimal places");
        }
        if (amount.compareTo(MIN_AMOUNT) < 0) {
            throw ApiException.badRequest("amount must be at least 0.01");
        }
        if (amount.compareTo(MAX_AMOUNT) > 0) {
            throw ApiException.badRequest("amount must be at most " + MAX_AMOUNT.toPlainString());
        }
        return amount;
    }

    static BigDecimal add(BigDecimal balance, BigDecimal amount) {
        BigDecimal result = balance.add(amount).setScale(SCALE, RoundingMode.UNNECESSARY);
        if (result.compareTo(MAX_BALANCE) > 0) {
            throw ApiException.unprocessable("Account balance limit exceeded");
        }
        return result;
    }

    static BigDecimal subtract(BigDecimal balance, BigDecimal amount) {
        if (balance.compareTo(amount) < 0) {
            throw ApiException.unprocessable("Insufficient funds");
        }
        return balance.subtract(amount).setScale(SCALE, RoundingMode.UNNECESSARY);
    }

    static String normalizeDescription(String rawDescription, String defaultDescription) {
        if (rawDescription == null || rawDescription.isBlank()) {
            return defaultDescription;
        }
        String description = rawDescription.trim();
        if (description.length() > MAX_DESCRIPTION_LENGTH) {
            throw ApiException.badRequest("description must be at most " + MAX_DESCRIPTION_LENGTH + " characters");
        }
        return description;
    }
}
