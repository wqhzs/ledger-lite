package com.ledgerlite.common.api;

import java.util.List;

public record ApiResponse<T>(String code, String message, T data, List<FieldError> errors) {
    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>("OK", "成功", data, List.of());
    }

    public static ApiResponse<Void> failure(String code, String message) {
        return failure(code, message, List.of());
    }

    public static ApiResponse<Void> failure(String code, String message, List<FieldError> errors) {
        return new ApiResponse<>(code, message, null, List.copyOf(errors));
    }

    public record FieldError(String field, String reason, String message) {
    }
}
