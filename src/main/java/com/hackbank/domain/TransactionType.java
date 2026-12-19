package com.hackbank.domain;

public enum TransactionType {
    /** Исходящая операция: деньги ушли со счёта. */
    DEBIT,
    /** Входящая операция: деньги поступили на счёт. */
    CREDIT
}
