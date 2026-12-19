package com.hackbank;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.cfg.JsonNodeFeature;
import com.fasterxml.jackson.databind.node.NullNode;
import com.hackbank.domain.Role;
import com.hackbank.domain.User;
import com.hackbank.repository.AccountRepository;
import com.hackbank.repository.AccountTransactionRepository;
import com.hackbank.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
abstract class AbstractApiTest {

    protected static final String PASSWORD = "StrongPass123!";

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected UserRepository userRepository;

    @Autowired
    protected AccountRepository accountRepository;

    @Autowired
    protected AccountTransactionRepository transactionRepository;

    @Autowired
    protected PasswordEncoder passwordEncoder;

    @BeforeEach
    void cleanDatabase() {
        transactionRepository.deleteAll();
        accountRepository.deleteAll();
        userRepository.deleteAll();
    }

    protected ApiResult get(String path, String token) throws Exception {
        return exchange(HttpMethod.GET, path, token, null);
    }

    protected ApiResult post(String path, String token, Object body) throws Exception {
        return exchange(HttpMethod.POST, path, token, body);
    }

    protected ApiResult patch(String path, String token, Object body) throws Exception {
        return exchange(HttpMethod.PATCH, path, token, body);
    }

    private ApiResult exchange(HttpMethod method, String path, String token, Object body) throws Exception {
        MockHttpServletRequestBuilder builder = request(method, path);
        if (token != null) {
            builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON);
            builder.content(objectMapper.writeValueAsString(body));
        }
        MvcResult mvcResult = mockMvc.perform(builder).andReturn();
        String content = mvcResult.getResponse().getContentAsString(StandardCharsets.UTF_8);
        // Читаем числа JSON как BigDecimal, чтобы проверки также контролировали масштаб денег (2 знака).
        JsonNode json = content == null || content.isBlank()
                ? NullNode.getInstance()
                : objectMapper.reader()
                        .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                        .without(JsonNodeFeature.STRIP_TRAILING_BIGDECIMAL_ZEROES)
                        .readTree(content);
        return new ApiResult(mvcResult.getResponse().getStatus(), json);
    }

    protected void assertStatus(ApiResult result, int expected) {
        assertEquals(expected, result.status(), () -> "Unexpected HTTP status. Response body: " + result.body());
    }

    protected ApiResult registerUser(String email, String password) throws Exception {
        return post("/api/v1/auth/register", null, Map.of("email", email, "password", password));
    }

    protected String registerAndGetToken(String email, String password) throws Exception {
        ApiResult result = registerUser(email, password);
        assertStatus(result, 201);
        return result.body().get("token").asText();
    }

    protected String loginAndGetToken(String email, String password) throws Exception {
        ApiResult result = post("/api/v1/auth/login", null, Map.of("email", email, "password", password));
        assertStatus(result, 200);
        return result.body().get("token").asText();
    }

    protected User createAdminDirectly(String email, String password) {
        return userRepository.saveAndFlush(new User(email, passwordEncoder.encode(password), Role.ADMIN));
    }

    protected JsonNode createAccount(String token, String currency) throws Exception {
        ApiResult result = post("/api/v1/accounts", token, Map.of("currency", currency));
        assertStatus(result, 201);
        return result.body();
    }

    protected JsonNode topUp(String token, String accountId, String amount) throws Exception {
        return topUp(token, accountId, amount, null);
    }

    protected JsonNode topUp(String token, String accountId, String amount, String description) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("amount", new BigDecimal(amount));
        if (description != null) {
            body.put("description", description);
        }
        ApiResult result = post("/api/v1/accounts/" + accountId + "/top-up", token, body);
        assertStatus(result, 200);
        return result.body();
    }

    protected Map<String, Object> transferBody(
            String fromAccountId,
            String toAccountNumber,
            String toEmail,
            String amount,
            String description
    ) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("fromAccountId", fromAccountId);
        if (toAccountNumber != null) {
            body.put("toAccountNumber", toAccountNumber);
        }
        if (toEmail != null) {
            body.put("toEmail", toEmail);
        }
        body.put("amount", new BigDecimal(amount));
        if (description != null) {
            body.put("description", description);
        }
        return body;
    }

    protected ApiResult transfer(String token, Map<String, Object> body) throws Exception {
        return post("/api/v1/transfers", token, body);
    }
}
