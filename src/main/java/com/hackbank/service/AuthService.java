package com.hackbank.service;

import com.hackbank.domain.Role;
import com.hackbank.domain.User;
import com.hackbank.dto.AuthResponse;
import com.hackbank.dto.LoginRequest;
import com.hackbank.dto.RegisterRequest;
import com.hackbank.dto.UserResponse;
import com.hackbank.exception.ApiException;
import com.hackbank.repository.UserRepository;
import com.hackbank.security.JwtService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;

@Service
public class AuthService {

    private static final int MIN_PASSWORD_LENGTH = 8;
    private static final int MAX_PASSWORD_LENGTH = 72;
    private static final int BCRYPT_MAX_BYTES = 72;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    /**
     * Регистрирует обычного USER (самостоятельная регистрация никогда не создаёт ADMIN) и сразу выдаёт JWT.
     */
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        if (email == null || email.isEmpty()) {
            throw ApiException.badRequest("email must not be blank");
        }
        validatePasswordForRegistration(request.password());
        if (userRepository.existsByEmail(email)) {
            throw ApiException.conflict("Email is already registered");
        }

        User user = new User(email, passwordEncoder.encode(request.password()), Role.USER);
        // saveAndFlush превращает гонку при одновременной регистрации с одинаковым email в DataIntegrityViolationException (409).
        userRepository.saveAndFlush(user);
        return issueToken(user);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String email = normalizeEmail(request.email());
        User user = email == null || email.isEmpty() ? null : userRepository.findByEmail(email).orElse(null);
        // Сначала проверяем пароль, чтобы не раскрывать статус блокировки тому, кто не знает пароль.
        if (user == null || !passwordMatches(request.password(), user.getPasswordHash())) {
            throw ApiException.unauthorized("Invalid email or password");
        }
        if (user.isBlocked()) {
            throw ApiException.userBlocked("User is blocked");
        }
        return issueToken(user);
    }

    @Transactional(readOnly = true)
    public UserResponse getCurrentUser(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> ApiException.notFound("User not found"));
        return UserResponse.from(user);
    }

    private AuthResponse issueToken(User user) {
        JwtService.IssuedToken issuedToken = jwtService.generateToken(user);
        return AuthResponse.of(issuedToken.token(), issuedToken.expiresInSeconds(), UserResponse.from(user));
    }

    private void validatePasswordForRegistration(String password) {
        if (password == null || password.length() < MIN_PASSWORD_LENGTH || password.length() > MAX_PASSWORD_LENGTH) {
            throw ApiException.badRequest(
                    "password must be between " + MIN_PASSWORD_LENGTH + " and " + MAX_PASSWORD_LENGTH + " characters"
            );
        }
        // BCrypt использует только первые 72 байта; отклоняем более длинные UTF-8 пароли, а не обрезаем их молча.
        if (password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            throw ApiException.badRequest("password must be at most 72 bytes in UTF-8");
        }
    }

    private boolean passwordMatches(String rawPassword, String passwordHash) {
        if (rawPassword == null || rawPassword.isEmpty()) {
            return false;
        }
        if (rawPassword.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            return false;
        }
        try {
            return passwordEncoder.matches(rawPassword, passwordHash);
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
