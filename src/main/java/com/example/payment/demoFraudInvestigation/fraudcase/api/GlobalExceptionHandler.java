package com.example.payment.demoFraudInvestigation.fraudcase.api;

import com.example.payment.demoFraudInvestigation.fraudcase.api.ApiModels.ApiError;
import com.example.payment.demoFraudInvestigation.fraudcase.application.Exceptions.*;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** Stable error contract: code, message, details. Never leaks stack traces or raw model output. */
@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private static ResponseEntity<ApiError> error(HttpStatus s, String code, String msg, List<String> details) {
        return ResponseEntity.status(s).body(new ApiError(code, msg, details, Instant.now()));
    }

    @ExceptionHandler(CaseNotFoundException.class)
    ResponseEntity<ApiError> notFound(CaseNotFoundException e) {
        return error(HttpStatus.NOT_FOUND, "CASE_NOT_FOUND", e.getMessage(), List.of());
    }

    @ExceptionHandler(InvalidStateException.class)
    ResponseEntity<ApiError> state(InvalidStateException e) {
        return error(HttpStatus.CONFLICT, "INVALID_STATE", e.getMessage(), List.of());
    }

    @ExceptionHandler(ValidationFailedException.class)
    ResponseEntity<ApiError> validation(ValidationFailedException e) {
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", e.getMessage(), e.details());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> beanValidation(MethodArgumentNotValidException e) {
        List<String> d = e.getBindingResult().getFieldErrors().stream().map(f -> f.getField() + " " + f.getDefaultMessage()).toList();
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Request validation failed", d);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class, IllegalArgumentException.class})
    ResponseEntity<ApiError> badRequest(Exception e) {
        return error(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "Malformed request or unknown value", List.of());
    }

    @ExceptionHandler(ProcessingException.class)
    ResponseEntity<ApiError> processing(ProcessingException e) {
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "PROCESSING_ERROR", e.getMessage(), List.of());
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<ApiError> noResource(NoResourceFoundException e) {
        return error(HttpStatus.NOT_FOUND, "NOT_FOUND", "Resource not found", List.of());
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ApiError> methodNotAllowed(HttpRequestMethodNotSupportedException e) {
        return error(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED", "HTTP method not supported for this endpoint", List.of());
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> other(Exception e) {
        log.error("Unhandled error", e);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Unexpected error", List.of());
    }
}
