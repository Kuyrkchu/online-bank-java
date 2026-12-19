package com.hackbank.exception;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Unified error response")
public record ApiError(

        @Schema(description = "Error timestamp (UTC)")
        Instant timestamp,

        @Schema(description = "HTTP status code", example = "400")
        int status,

        @Schema(description = "HTTP reason phrase", example = "Bad Request")
        String error,

        @Schema(description = "Machine-readable error code", example = "VALIDATION_ERROR")
        String code,

        @Schema(description = "Human-readable error message", example = "Validation failed")
        String message,

        @Schema(description = "Request path", example = "/api/v1/auth/register")
        String path,

        @Schema(description = "Field errors for validation failures (only present when applicable)")
        Map<String, String> fieldErrors
) {

    public static ApiError of(HttpStatus status, String code, String message, String path) {
        return new ApiError(
                Instant.now().truncatedTo(ChronoUnit.MILLIS),
                status.value(),
                status.getReasonPhrase(),
                code,
                message,
                path,
                null
        );
    }

    public static ApiError validation(String message, String path, Map<String, String> fieldErrors) {
        HttpStatus status = HttpStatus.BAD_REQUEST;
        return new ApiError(
                Instant.now().truncatedTo(ChronoUnit.MILLIS),
                status.value(),
                status.getReasonPhrase(),
                "VALIDATION_ERROR",
                message,
                path,
                fieldErrors
        );
    }
}
