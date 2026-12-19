package com.hackbank.repository;

import com.hackbank.domain.Currency;

import java.util.UUID;

/**
 * Проекция только для чтения, используемая до захвата блокировок строк: благодаря ей в контексте
 * персистентности не остаётся устаревшая сущность Account к моменту выполнения блокирующего запроса.
 */
public record AccountPreview(UUID id, Currency currency, UUID ownerId, boolean ownerBlocked) {
}
