package com.syfe.finance.api;

import org.springframework.http.HttpStatus;

import java.util.Map;

/** An expected request failure with a message safe for the client. */
public final class ApiException extends RuntimeException {
    private final HttpStatus status;
    private final ApiError error;

    /** Creates a request-level failure. */
    public ApiException(HttpStatus status, String message) {
        this(status, ApiError.of(status, message));
    }

    private ApiException(HttpStatus status, ApiError error) {
        super(error.message());
        this.status = status;
        this.error = error;
    }

    /** Identifies the field that failed a business rule. */
    public static ApiException invalid(String field, String reason) {
        return new ApiException(HttpStatus.BAD_REQUEST,
                new ApiError("VALIDATION_ERROR", "Invalid request", Map.of(field, reason)));
    }

    HttpStatus status() {
        return status;
    }

    ApiError error() {
        return error;
    }
}
