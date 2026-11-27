package com.societyos.shared.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.List;

public record ApiResponse<T>(
    boolean success,
    T data,
    ApiError error,
    String traceId,
    @JsonProperty("timestamp") String timestamp
) {

    public static <T> ApiResponse<T> ok(T data, String traceId) {
        return new ApiResponse<>(true, data, null, traceId, Instant.now().toString());
    }

    public static <T> ApiResponse<T> error(ApiError error, String traceId) {
        return new ApiResponse<>(false, null, error, traceId, Instant.now().toString());
    }

    public record ApiError(
        String code,
        String message,
        List<FieldError> fieldErrors
    ) {
        public static ApiError of(String code, String message) {
            return new ApiError(code, message, null);
        }

        public static ApiError withFields(String code, String message, List<FieldError> fieldErrors) {
            return new ApiError(code, message, fieldErrors);
        }
    }

    public record FieldError(String field, String message, String code) {}
}
