package com.hackbank.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    public static final String BEARER_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI hackBankOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("HackBank MVP API")
                        .version("1.0.0")
                        .description("""
                                Demo online bank REST API (hackathon MVP, mock data only).
                                JWT authentication: call POST /api/v1/auth/login (or /register), then click Authorize
                                in Swagger UI and paste the token. Admin endpoints require a user with the ADMIN role.
                                """))
                .components(new Components().addSecuritySchemes(
                        BEARER_SCHEME,
                        new SecurityScheme()
                                .name(BEARER_SCHEME)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("JWT access token from /api/v1/auth/login")
                ))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME));
    }
}
