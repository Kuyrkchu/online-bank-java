package com.hackbank.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "System", description = "Public service health check")
public class HealthController {

    @GetMapping("/health")
    @SecurityRequirements
    @Operation(summary = "Health check")
    public HealthResponse health() {
        return new HealthResponse("UP", "hackbank", Instant.now().truncatedTo(ChronoUnit.MILLIS));
    }

    public record HealthResponse(String status, String service, Instant timestamp) {
    }
}
