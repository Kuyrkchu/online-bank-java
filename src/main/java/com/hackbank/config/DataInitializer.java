package com.hackbank.config;

import com.hackbank.domain.Currency;
import com.hackbank.domain.Role;
import com.hackbank.domain.User;
import com.hackbank.dto.AccountResponse;
import com.hackbank.dto.CreateAccountRequest;
import com.hackbank.dto.TopUpRequest;
import com.hackbank.repository.AccountRepository;
import com.hackbank.repository.UserRepository;
import com.hackbank.service.AccountService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Locale;

/**
 * Наполняет пустую БД демо-администратором и двумя демо-клиентами со счетами и начальными mock-пополнениями.
 * Отключается через app.seed.enabled=false (переменная окружения SEED_ENABLED=false).
 */
@Component
@ConditionalOnProperty(prefix = "app.seed", name = "enabled", havingValue = "true", matchIfMissing = true)
public class DataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);
    private static final String INITIAL_BALANCE_DESCRIPTION = "Initial demo balance";

    private final UserRepository userRepository;
    private final AccountRepository accountRepository;
    private final AccountService accountService;
    private final PasswordEncoder passwordEncoder;

    private final String adminEmail;
    private final String adminPassword;
    private final String demoEmail;
    private final String demoPassword;
    private final String aliceEmail;
    private final String alicePassword;

    public DataInitializer(
            UserRepository userRepository,
            AccountRepository accountRepository,
            AccountService accountService,
            PasswordEncoder passwordEncoder,
            @Value("${app.seed.admin-email}") String adminEmail,
            @Value("${app.seed.admin-password}") String adminPassword,
            @Value("${app.seed.demo-email}") String demoEmail,
            @Value("${app.seed.demo-password}") String demoPassword,
            @Value("${app.seed.alice-email}") String aliceEmail,
            @Value("${app.seed.alice-password}") String alicePassword
    ) {
        this.userRepository = userRepository;
        this.accountRepository = accountRepository;
        this.accountService = accountService;
        this.passwordEncoder = passwordEncoder;
        this.adminEmail = normalizeEmail(adminEmail);
        this.adminPassword = adminPassword;
        this.demoEmail = normalizeEmail(demoEmail);
        this.demoPassword = demoPassword;
        this.aliceEmail = normalizeEmail(aliceEmail);
        this.alicePassword = alicePassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        ensureUser(adminEmail, adminPassword, Role.ADMIN);
        User demo = ensureUser(demoEmail, demoPassword, Role.USER);
        seedDemoAccountsIfEmpty(demo);
        User alice = ensureUser(aliceEmail, alicePassword, Role.USER);
        seedAliceAccountsIfEmpty(alice);

        log.info("Demo data is ready. Admin: {}, demo users: {}, {} (passwords are configured via app.seed.* / README).",
                adminEmail, demoEmail, aliceEmail);
    }

    private User ensureUser(String email, String rawPassword, Role role) {
        return userRepository.findByEmail(email).orElseGet(() -> {
            User saved = userRepository.save(new User(email, passwordEncoder.encode(rawPassword), role));
            log.info("Seeded {} user {}", role, email);
            return saved;
        });
    }

    private void seedDemoAccountsIfEmpty(User demo) {
        if (!accountRepository.findByOwnerId(demo.getId()).isEmpty()) {
            return;
        }
        AccountResponse rub = accountService.createAccount(demo.getId(), new CreateAccountRequest(Currency.RUB));
        accountService.topUp(demo.getId(), rub.id(),
                new TopUpRequest(new BigDecimal("50000.00"), INITIAL_BALANCE_DESCRIPTION));
        AccountResponse usd = accountService.createAccount(demo.getId(), new CreateAccountRequest(Currency.USD));
        accountService.topUp(demo.getId(), usd.id(),
                new TopUpRequest(new BigDecimal("1000.00"), INITIAL_BALANCE_DESCRIPTION));
    }

    private void seedAliceAccountsIfEmpty(User alice) {
        if (!accountRepository.findByOwnerId(alice.getId()).isEmpty()) {
            return;
        }
        AccountResponse rub = accountService.createAccount(alice.getId(), new CreateAccountRequest(Currency.RUB));
        accountService.topUp(alice.getId(), rub.id(),
                new TopUpRequest(new BigDecimal("15000.00"), INITIAL_BALANCE_DESCRIPTION));
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
