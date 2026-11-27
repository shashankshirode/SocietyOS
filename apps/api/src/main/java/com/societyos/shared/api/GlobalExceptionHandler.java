package com.societyos.shared.api;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.List;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleValidation(
            MethodArgumentNotValidException ex, HttpServletRequest request) {
        var fieldErrors = ex.getBindingResult().getFieldErrors().stream()
            .map(fe -> new ApiResponse.FieldError(fe.getField(), fe.getDefaultMessage(), "VALIDATION_ERROR"))
            .collect(Collectors.toList());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(
            ApiResponse.error(ApiResponse.ApiError.withFields("VALIDATION_FAILED", "Request validation failed", fieldErrors), traceId(request))
        );
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleConstraintViolation(
            ConstraintViolationException ex, HttpServletRequest request) {
        var fieldErrors = ex.getConstraintViolations().stream()
            .map(cv -> new ApiResponse.FieldError(cv.getPropertyPath().toString(), cv.getMessage(), "CONSTRAINT_VIOLATION"))
            .collect(Collectors.toList());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(
            ApiResponse.error(ApiResponse.ApiError.withFields("VALIDATION_FAILED", "Constraint violation", fieldErrors), traceId(request))
        );
    }

    @ExceptionHandler(SocietyOsException.class)
    public ResponseEntity<ApiResponse<Void>> handleDomainException(
            SocietyOsException ex, HttpServletRequest request) {
        log.warn("Domain exception: code={} message={}", ex.getCode(), ex.getMessage());
        return ResponseEntity.status(ex.getHttpStatus()).body(
            ApiResponse.error(ApiResponse.ApiError.of(ex.getCode(), ex.getMessage()), traceId(request))
        );
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(
            ApiResponse.error(ApiResponse.ApiError.of("INVALID_PARAMETER", "Invalid parameter: " + ex.getName()), traceId(request))
        );
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleGeneric(Exception ex, HttpServletRequest request) {
        log.error("Unhandled exception", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(
            ApiResponse.error(ApiResponse.ApiError.of("INTERNAL_ERROR", "An internal error occurred"), traceId(request))
        );
    }

    private String traceId(HttpServletRequest request) {
        return request.getHeader("X-Correlation-Id");
    }
}
