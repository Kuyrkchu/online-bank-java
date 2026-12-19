package com.hackbank.security;

import com.hackbank.domain.Role;

import java.util.UUID;

/**
 * Аутентифицированный пользователь (principal), хранящийся в SecurityContext текущего запроса.
 */
public record AuthenticatedUser(UUID id, String email, Role role) {
}
