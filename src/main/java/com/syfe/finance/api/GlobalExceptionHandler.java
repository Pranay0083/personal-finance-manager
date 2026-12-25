package com.syfe.finance.api;

import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.Map;
import java.util.TreeMap;

import static org.springframework.http.HttpStatus.*;

/** Translates controller and persistence failures into the API's JSON envelope. */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {
    private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ApiError> requestFailure(ApiException ex) {
        return ResponseEntity.status(ex.status()).body(ex.error());
    }

    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<ApiError> authentication() {
        return error(UNAUTHORIZED, "Authentication failed");
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiError> forbidden() {
        return error(FORBIDDEN, "Access denied");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiError> integrity(DataIntegrityViolationException ex) {
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation && violation.getConstraintName() != null) {
                return switch (violation.getConstraintName()) {
                    case "uq_user_email" -> error(CONFLICT, "Email already registered");
                    case "uq_category_owner_name" -> error(CONFLICT, "Category already exists");
                    case "fk_transaction_owned_category", "fk_summary_owned_category" ->
                            error(BAD_REQUEST, "Category is unavailable or in use");
                    case "ck_goal_period" -> requestFailure(ApiException.invalid("targetDate", "Must follow startDate"));
                    default -> unexpected(ex);
                };
            }
        }
        return unexpected(ex);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        HttpStatus http = HttpStatus.valueOf(status.value());
        Map<String, String> fields = new TreeMap<>();
        String message = http.getReasonPhrase();
        if (ex instanceof MethodArgumentNotValidException validation) {
            validation.getFieldErrors().forEach(e -> fields.putIfAbsent(e.getField(), e.getDefaultMessage()));
            message = "Invalid request";
        } else if (ex instanceof HandlerMethodValidationException validation && !validation.isForReturnValue()) {
            validation.getParameterValidationResults().forEach(result -> {
                String name = result.getMethodParameter().getParameterName();
                result.getResolvableErrors().forEach(e ->
                        fields.putIfAbsent(name == null ? "parameter" : name, e.getDefaultMessage()));
            });
            message = "Invalid request parameters";
        } else if (ex instanceof HttpMessageNotReadableException) {
            message = NestedExceptionUtils.getMostSpecificCause(ex) instanceof UnrecognizedPropertyException
                    ? "Unexpected request field" : "Missing or malformed JSON, or invalid field format";
        }
        ApiError response = fields.isEmpty() ? ApiError.of(http, message)
                : new ApiError("VALIDATION_ERROR", message, fields);
        return super.handleExceptionInternal(ex, response, headers, status, request);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> unexpected(Exception ex) {
        LOG.error("Unexpected request failure of type {}", ex.getClass().getName());
        return error(INTERNAL_SERVER_ERROR, "Unable to complete request");
    }

    private ResponseEntity<ApiError> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(ApiError.of(status, message));
    }
}
