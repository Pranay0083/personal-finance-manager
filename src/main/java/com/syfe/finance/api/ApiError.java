package com.syfe.finance.api;

import org.springframework.http.HttpStatus;

import java.util.Map;

/** Public error envelope shared by MVC and the security filter chain. */
public record ApiError(String code, String message, Map<String, String> fields) {

    /** Creates an error without exposing exception details or rejected values. */
    public static ApiError of(HttpStatus status, String message) {
        return new ApiError(status == HttpStatus.BAD_REQUEST ? "VALIDATION_ERROR" : status.name(),
                message, Map.of());
    }
}
