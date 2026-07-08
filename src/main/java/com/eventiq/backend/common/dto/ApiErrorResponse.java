package com.eventiq.backend.common.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;

/**
 * Consistent error response shape returned by every endpoint, per Section 7
 * ("Global exception handling ... one @ControllerAdvice producing a
 * consistent error response shape").
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiErrorResponse(
        String code,
        String message,
        Instant timestamp,
        String path,
        List<ValidationError> validationErrors
) {

    public record ValidationError(String field, String message) {
    }

    public static ApiErrorResponse of(String code, String message, String path) {
        return new ApiErrorResponse(code, message, Instant.now(), path, null);
    }

    public static ApiErrorResponse withValidationErrors(
            String code, String message, String path, List<ValidationError> validationErrors) {
        return new ApiErrorResponse(code, message, Instant.now(), path, validationErrors);
    }
}
