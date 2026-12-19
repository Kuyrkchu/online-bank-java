package com.hackbank;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OpenApiIntegrationTest extends AbstractApiTest {

    @Test
    void openApiDocumentDescribesAllRequiredEndpointsAndJwtSecurity() throws Exception {
        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode document = objectMapper.readTree(
                result.getResponse().getContentAsString(StandardCharsets.UTF_8)
        );

        assertEquals("HackBank MVP API", document.at("/info/title").asText());
        assertEquals("1.0.0", document.at("/info/version").asText());
        assertEquals("bearer", document.at("/components/securitySchemes/bearerAuth/scheme").asText());
        assertEquals("JWT", document.at("/components/securitySchemes/bearerAuth/bearerFormat").asText());

        JsonNode paths = document.get("paths");
        List<String> requiredOperations = List.of(
                "POST /api/v1/auth/register",
                "POST /api/v1/auth/login",
                "GET /api/v1/auth/me",
                "GET /api/v1/accounts",
                "POST /api/v1/accounts",
                "POST /api/v1/accounts/{accountId}/top-up",
                "GET /api/v1/accounts/{accountId}/transactions",
                "POST /api/v1/transfers",
                "GET /api/v1/admin/users",
                "PATCH /api/v1/admin/users/{userId}/block",
                "PATCH /api/v1/admin/users/{userId}/unblock",
                "GET /api/v1/health"
        );
        for (String operation : requiredOperations) {
            String[] parts = operation.split(" ", 2);
            String method = parts[0].toLowerCase();
            String path = parts[1];
            assertTrue(paths.has(path), "Missing OpenAPI path: " + path);
            assertTrue(paths.get(path).has(method), "Missing OpenAPI operation: " + operation);
            String summary = paths.get(path).get(method).at("/summary").asText();
            assertFalse(summary.isBlank(), "Operation must have a summary: " + operation);
        }
    }

    @Test
    void swaggerUiAndHealthAreAvailableWithoutAuthentication() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/swagger-ui.html"));

        mockMvc.perform(MockMvcRequestBuilders.get("/swagger-ui/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML));

        mockMvc.perform(MockMvcRequestBuilders.get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection());

        MvcResult healthResult = mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/health"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode health = objectMapper.readTree(healthResult.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertEquals("UP", health.get("status").asText());
        assertEquals("hackbank", health.get("service").asText());
        assertFalse(health.get("timestamp").asText().isBlank());
    }
}
