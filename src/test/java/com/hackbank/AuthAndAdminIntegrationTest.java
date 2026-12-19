package com.hackbank;

import com.fasterxml.jackson.databind.JsonNode;
import com.hackbank.domain.Role;
import com.hackbank.domain.User;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class AuthAndAdminIntegrationTest extends AbstractApiTest {

    @Test
    void registerStoresBcryptHashAndReturnsJwtWithUserRole() throws Exception {
        ApiResult result = registerUser("Ivan@Example.com", PASSWORD);

        assertStatus(result, 201);
        JsonNode body = result.body();
        assertFalse(body.get("token").asText().isBlank());
        assertEquals("Bearer", body.get("tokenType").asText());
        assertEquals(3600, body.get("expiresIn").asLong());

        JsonNode user = body.get("user");
        assertEquals("ivan@example.com", user.get("email").asText());
        assertEquals("USER", user.get("role").asText());
        assertFalse(user.get("blocked").asBoolean());
        assertNotNull(user.get("id").asText());
        assertNotNull(user.get("createdAt").asText());

        User stored = userRepository.findByEmail("ivan@example.com").orElseThrow();
        assertNotEquals(PASSWORD, stored.getPasswordHash());
        assertTrue(stored.getPasswordHash().startsWith("$2"), "BCrypt hashes start with $2");
        assertTrue(passwordEncoder.matches(PASSWORD, stored.getPasswordHash()));
        assertEquals(Role.USER, stored.getRole());
        assertFalse(stored.isBlocked());

        assertFalse(result.body().toString().contains("password"), "Response must not expose password fields");
    }

    @Test
    void registrationCannotSelfAssignAdminRole() throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("email", "wannabe-admin@example.com");
        body.put("password", PASSWORD);
        body.put("role", "ADMIN");

        ApiResult result = post("/api/v1/auth/register", null, body);

        assertStatus(result, 201);
        assertEquals("USER", result.body().get("user").get("role").asText());
        User stored = userRepository.findByEmail("wannabe-admin@example.com").orElseThrow();
        assertEquals(Role.USER, stored.getRole());
    }

    @Test
    void registerRejectsDuplicateEmailIgnoringCase() throws Exception {
        assertStatus(registerUser("user@example.com", PASSWORD), 201);

        ApiResult duplicate = registerUser("USER@EXAMPLE.COM", PASSWORD);

        assertStatus(duplicate, 409);
        assertEquals("CONFLICT", duplicate.body().get("code").asText());
        assertEquals("Email is already registered", duplicate.body().get("message").asText());
        assertEquals(1, userRepository.count());
    }

    @Test
    void registerValidatesEmailPasswordAndJson() throws Exception {
        ApiResult badEmail = registerUser("not-an-email", PASSWORD);
        assertStatus(badEmail, 400);
        assertEquals("VALIDATION_ERROR", badEmail.body().get("code").asText());
        assertTrue(badEmail.body().get("fieldErrors").has("email"));

        ApiResult shortPassword = registerUser("user@example.com", "short");
        assertStatus(shortPassword, 400);
        assertEquals("VALIDATION_ERROR", shortPassword.body().get("code").asText());
        assertTrue(shortPassword.body().get("fieldErrors").has("password"));

        ApiResult emptyBody = post("/api/v1/auth/register", null, Map.of());
        assertStatus(emptyBody, 400);
        assertTrue(emptyBody.body().get("fieldErrors").has("email"));
        assertTrue(emptyBody.body().get("fieldErrors").has("password"));

        ApiResult malformed = post("/api/v1/auth/register", null, "{not-json");
        assertStatus(malformed, 400);
        assertEquals("INVALID_REQUEST", malformed.body().get("code").asText());

        assertEquals(0, userRepository.count());
    }

    @Test
    void loginIsCaseInsensitiveAndRejectsWrongCredentials() throws Exception {
        assertStatus(registerUser("User@Example.com", PASSWORD), 201);

        ApiResult login = post("/api/v1/auth/login", null, Map.of("email", "USER@EXAMPLE.COM", "password", PASSWORD));
        assertStatus(login, 200);
        assertFalse(login.body().get("token").asText().isBlank());
        assertEquals("user@example.com", login.body().get("user").get("email").asText());

        ApiResult wrongPassword = post("/api/v1/auth/login", null,
                Map.of("email", "user@example.com", "password", "WrongPass123!"));
        assertStatus(wrongPassword, 401);
        assertEquals("UNAUTHORIZED", wrongPassword.body().get("code").asText());
        assertEquals("Invalid email or password", wrongPassword.body().get("message").asText());

        ApiResult unknownEmail = post("/api/v1/auth/login", null,
                Map.of("email", "nobody@example.com", "password", PASSWORD));
        assertStatus(unknownEmail, 401);
        assertEquals("Invalid email or password", unknownEmail.body().get("message").asText());
    }

    @Test
    void meRequiresValidJwtAndReturnsCurrentProfile() throws Exception {
        ApiResult registration = registerUser("user@example.com", PASSWORD);
        assertStatus(registration, 201);
        String token = registration.body().get("token").asText();
        String userId = registration.body().get("user").get("id").asText();

        ApiResult noToken = get("/api/v1/auth/me", null);
        assertStatus(noToken, 401);
        assertEquals("UNAUTHORIZED", noToken.body().get("code").asText());

        ApiResult garbageToken = get("/api/v1/auth/me", "not-a-jwt");
        assertStatus(garbageToken, 401);

        int tamperIndex = token.length() / 2;
        char replacement = token.charAt(tamperIndex) == 'a' ? 'b' : 'a';
        String tampered = token.substring(0, tamperIndex) + replacement + token.substring(tamperIndex + 1);
        ApiResult tamperedToken = get("/api/v1/auth/me", tampered);
        assertStatus(tamperedToken, 401);

        ApiResult me = get("/api/v1/auth/me", token);
        assertStatus(me, 200);
        assertEquals(userId, me.body().get("id").asText());
        assertEquals("user@example.com", me.body().get("email").asText());
        assertEquals("USER", me.body().get("role").asText());
        assertFalse(me.body().get("blocked").asBoolean());
    }

    @Test
    void adminListsUsersAndRegularUserCannotAccessAdminApi() throws Exception {
        createAdminDirectly("admin@bank.local", "AdminPass123!");
        assertStatus(registerUser("user@example.com", PASSWORD), 201);
        String adminToken = loginAndGetToken("admin@bank.local", "AdminPass123!");
        String userToken = loginAndGetToken("user@example.com", PASSWORD);

        ApiResult users = get("/api/v1/admin/users", adminToken);
        assertStatus(users, 200);
        assertTrue(users.body().isArray());
        assertEquals(2, users.body().size());
        assertEquals("ADMIN", findUser(users.body(), "admin@bank.local").get("role").asText());
        assertEquals("USER", findUser(users.body(), "user@example.com").get("role").asText());
        assertFalse(users.body().toString().contains("passwordHash"));
        assertFalse(users.body().toString().contains(PASSWORD));

        ApiResult forbidden = get("/api/v1/admin/users", userToken);
        assertStatus(forbidden, 403);
        assertEquals("FORBIDDEN", forbidden.body().get("code").asText());

        ApiResult anonymous = get("/api/v1/admin/users", null);
        assertStatus(anonymous, 401);
    }

    @Test
    void adminBlockTakesEffectImmediatelyAndUnblockRestoresAccess() throws Exception {
        createAdminDirectly("admin@bank.local", "AdminPass123!");
        ApiResult registration = registerUser("bob@example.com", PASSWORD);
        assertStatus(registration, 201);
        String bobToken = registration.body().get("token").asText();
        String bobId = registration.body().get("user").get("id").asText();
        String adminToken = loginAndGetToken("admin@bank.local", "AdminPass123!");

        ApiResult blocked = patch("/api/v1/admin/users/" + bobId + "/block", adminToken, null);
        assertStatus(blocked, 200);
        assertTrue(blocked.body().get("blocked").asBoolean());
        assertEquals(bobId, blocked.body().get("id").asText());

        ApiResult meWithOldToken = get("/api/v1/auth/me", bobToken);
        assertStatus(meWithOldToken, 403);
        assertEquals("USER_BLOCKED", meWithOldToken.body().get("code").asText());

        ApiResult createAccountWithOldToken = post("/api/v1/accounts", bobToken, Map.of("currency", "RUB"));
        assertStatus(createAccountWithOldToken, 403);
        assertEquals("USER_BLOCKED", createAccountWithOldToken.body().get("code").asText());

        ApiResult loginBlocked = post("/api/v1/auth/login", null,
                Map.of("email", "bob@example.com", "password", PASSWORD));
        assertStatus(loginBlocked, 403);
        assertEquals("USER_BLOCKED", loginBlocked.body().get("code").asText());

        ApiResult loginWrongPassword = post("/api/v1/auth/login", null,
                Map.of("email", "bob@example.com", "password", "WrongPass123!"));
        assertStatus(loginWrongPassword, 401);

        ApiResult blockAgain = patch("/api/v1/admin/users/" + bobId + "/block", adminToken, null);
        assertStatus(blockAgain, 200);
        assertTrue(blockAgain.body().get("blocked").asBoolean());

        ApiResult unblocked = patch("/api/v1/admin/users/" + bobId + "/unblock", adminToken, null);
        assertStatus(unblocked, 200);
        assertFalse(unblocked.body().get("blocked").asBoolean());

        ApiResult meAfterUnblock = get("/api/v1/auth/me", bobToken);
        assertStatus(meAfterUnblock, 200);
        assertEquals("bob@example.com", meAfterUnblock.body().get("email").asText());
        assertFalse(meAfterUnblock.body().get("blocked").asBoolean());
        assertFalse(loginAndGetToken("bob@example.com", PASSWORD).isBlank());

        ApiResult userCannotUnblock = patch("/api/v1/admin/users/" + bobId + "/unblock", bobToken, null);
        assertStatus(userCannotUnblock, 403);
        assertEquals("FORBIDDEN", userCannotUnblock.body().get("code").asText());
    }

    @Test
    void adminCannotBlockSelfAndUnknownUserReturns404() throws Exception {
        User admin = createAdminDirectly("admin@bank.local", "AdminPass123!");
        String adminToken = loginAndGetToken("admin@bank.local", "AdminPass123!");

        ApiResult selfBlock = patch("/api/v1/admin/users/" + admin.getId() + "/block", adminToken, null);
        assertStatus(selfBlock, 400);
        assertEquals("BAD_REQUEST", selfBlock.body().get("code").asText());
        assertEquals("Administrator cannot block themselves", selfBlock.body().get("message").asText());
        assertFalse(userRepository.findById(admin.getId()).orElseThrow().isBlocked());

        ApiResult unknown = patch("/api/v1/admin/users/" + UUID.randomUUID() + "/block", adminToken, null);
        assertStatus(unknown, 404);
        assertEquals("NOT_FOUND", unknown.body().get("code").asText());

        ApiResult unknownUnblock = patch("/api/v1/admin/users/" + UUID.randomUUID() + "/unblock", adminToken, null);
        assertStatus(unknownUnblock, 404);
    }

    private JsonNode findUser(JsonNode users, String email) {
        for (JsonNode user : users) {
            if (email.equals(user.get("email").asText())) {
                return user;
            }
        }
        fail("User not found in response: " + email);
        return null;
    }
}
