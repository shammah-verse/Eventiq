package com.eventiq.backend.common.exception;

import org.springframework.http.HttpStatus;

/**
 * Base type for exceptions that should be translated into a structured API
 * error response by {@link GlobalExceptionHandler}. Every subclass carries an
 * explicit HTTP status and a stable machine-readable error code so frontend
 * clients can branch on {@code code} rather than parsing {@code message}.
 */
public abstract class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String errorCode;

    protected ApiException(HttpStatus status, String errorCode, String message) {
        super(message);
        this.status = status;
        this.errorCode = errorCode;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
