package com.societyos.shared.api;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final String ERR_VALIDATION_FAILED = "VALIDATION_FAILED";

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleValidation(
            MethodArgumentNotValidException ex, HttpServletRequest request) {
        var fieldErrors = ex.getBindingResult().getFieldErrors().stream()
            .map(fe -> new ApiResponse.FieldError(fe.getField(), fe.getDefaultMessage(), "VALIDATION_ERROR"))
            .toList();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(
            ApiResponse.error(
                ApiResponse.ApiError.withFields(ERR_VALIDATION_FAILED, "Request validation failed", fieldErrors),
                ApiConstants.extractTraceId(request)
            )
        );
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleConstraintViolation(
            ConstraintViolationException ex, HttpServletRequest request) {
        var fieldErrors = ex.getConstraintViolations().stream()
            .map(cv -> new ApiResponse.FieldError(cv.getPropertyPath().toString(), cv.getMessage(), "CONSTRAINT_VIOLATION"))
            .toList();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(
            ApiResponse.error(
                ApiResponse.ApiError.withFields(ERR_VALIDATION_FAILED, "Constraint violation", fieldErrors),
                ApiConstants.extractTraceId(request)
            )
        );
    }

    @ExceptionHandler(SocietyOsException.class)
    public ResponseEntity<ApiResponse<Void>> handleDomainException(
            SocietyOsException ex, HttpServletRequest request) {
        LOG.warn("Domain exception: code={} message={}", ex.getCode(), ex.getMessage());
        return ResponseEntity.status(DbSupport.nonNull(ex.getHttpStatus())).body(
            ApiResponse.error(ApiResponse.ApiError.of(ex.getCode(), ex.getMessage()), ApiConstants.extractTraceId(request))
        );
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(
            ApiResponse.error(
                ApiResponse.ApiError.of("INVALID_PARAMETER", "Invalid parameter: " + ex.getName()),
                ApiConstants.extractTraceId(request)
            )
        );
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiResponse<Void>> handleMissingParam(
            MissingServletRequestParameterException ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(
            ApiResponse.error(
                ApiResponse.ApiError.of("MISSING_PARAMETER", "Required parameter missing: " + ex.getParameterName()),
                ApiConstants.extractTraceId(request)
            )
        );
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> handleUnreadableBody(
            HttpMessageNotReadableException ex, HttpServletRequest request) {
        LOG.warn("Malformed request payload: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(
            ApiResponse.error(
                ApiResponse.ApiError.of("MALFORMED_JSON", "Request body is missing or malformed JSON"),
                ApiConstants.extractTraceId(request)
            )
        );
    }

    @ExceptionHandler(EmptyResultDataAccessException.class)
    public ResponseEntity<ApiResponse<Void>> handleEmptyResult(
            EmptyResultDataAccessException ex, HttpServletRequest request) {
        LOG.warn("Resource lookup returned no matching record: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(
            ApiResponse.error(
                ApiResponse.ApiError.of("NOT_FOUND", "Requested resource was not found"),
                ApiConstants.extractTraceId(request)
            )
        );
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiResponse<Void>> handleIllegalArgument(
            IllegalArgumentException ex, HttpServletRequest request) {
        LOG.warn("Invalid argument: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(
            ApiResponse.error(
                ApiResponse.ApiError.of("INVALID_ARGUMENT", "Invalid identifier or argument value"),
                ApiConstants.extractTraceId(request)
            )
        );
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Void>> handleAccessDenied(
            AccessDeniedException ex, HttpServletRequest request) {
        LOG.warn("Access denied on {}: {}", request.getRequestURI(), ex.getMessage());
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(
            ApiResponse.error(
                ApiResponse.ApiError.of("PERMISSION_DENIED", "Access denied"),
                ApiConstants.extractTraceId(request)
            )
        );
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleGeneric(Exception ex, HttpServletRequest request) {
        LOG.error("Unhandled exception", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(
            ApiResponse.error(
                ApiResponse.ApiError.of("INTERNAL_ERROR", "An internal error occurred"),
                ApiConstants.extractTraceId(request)
            )
        );
    }
}
