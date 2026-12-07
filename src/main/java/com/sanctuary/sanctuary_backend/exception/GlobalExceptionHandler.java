package com.sanctuary.sanctuary_backend.exception;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.http.MediaType;
import lombok.extern.slf4j.Slf4j;
import java.time.Instant;
import java.util.Arrays;
import java.util.stream.Collectors;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(SightingNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleSightingNotFound(
            SightingNotFoundException ex, HttpServletRequest request) {
        log.warn("Sighting not found at [{}]: {}", request.getRequestURI(), ex.getMessage());
        return buildResponse(HttpStatus.NOT_FOUND, ex.getMessage(), request);
    }

    @ExceptionHandler(DuplicateConfirmationException.class)
    public ResponseEntity<ErrorResponse> handleDuplicateConfirmation(
            DuplicateConfirmationException ex, HttpServletRequest request) {
        log.warn("Duplicate confirmation attempt at [{}]: {}", request.getRequestURI(), ex.getMessage());
        return buildResponse(HttpStatus.CONFLICT, ex.getMessage(), request);
    }
    
    @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleNoResourceFound(
            org.springframework.web.servlet.resource.NoResourceFoundException ex, HttpServletRequest request) {
        log.warn("No route found for [{}]", request.getRequestURI());
        return buildResponse(HttpStatus.NOT_FOUND, "Resource not found", request);
    }
    
    @ExceptionHandler(UnauthorizedSightingActionException.class)
    public ResponseEntity<ErrorResponse> handleUnauthorizedSightingAction(
        UnauthorizedSightingActionException ex, HttpServletRequest request
    ) {
        return buildResponse(HttpStatus.FORBIDDEN, ex.getMessage(), request);
    }

    // Names the bad fields only; never echoes the submitted values back
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(
            MethodArgumentNotValidException ex, HttpServletRequest request) {
        String fields = ex.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getField)
                .distinct()
                .sorted()
                .collect(Collectors.joining(", "));
        log.warn("Validation failed at [{}] on fields: {}", request.getRequestURI(), fields);
        return buildResponse(HttpStatus.BAD_REQUEST, "Invalid fields: " + fields, request);
    }

    // Jackson's message quotes the bad input back, so return a fixed one instead
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadableBody(
            HttpMessageNotReadableException ex, HttpServletRequest request) {
        return buildResponse(HttpStatus.BAD_REQUEST, "Malformed request body", request);
    }

    // Exception text can hold SQL values, emails or user IDs, so it goes in neither the
    // response nor the log. The type and our failing line are enough to find the bug.
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGenericException(
            Exception ex, HttpServletRequest request) {
        log.error("Unhandled {} at [{}], thrown from {}",
                ex.getClass().getName(), request.getRequestURI(), firstSanctuaryFrame(ex));
        return buildResponse(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred", request);
    }

    private static String firstSanctuaryFrame(Exception ex) {
        return Arrays.stream(ex.getStackTrace())
                .filter(frame -> frame.getClassName().startsWith("com.sanctuary"))
                .findFirst()
                .map(StackTraceElement::toString)
                .orElse("outside Sanctuary code");
    }

    private ResponseEntity<ErrorResponse> buildResponse(
                HttpStatus status, String message, HttpServletRequest request) {
            ErrorResponse errorResponse = new ErrorResponse(
                    status.value(),
                    message,
                    Instant.now(),
                    request.getRequestURI()
            );
            return ResponseEntity.status(status)
                    .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                    .body(errorResponse);
    }
}