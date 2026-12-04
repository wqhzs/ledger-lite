package com.ledgerlite.common.api;

import org.springframework.http.HttpStatus;

import java.util.List;

public class ApiException extends RuntimeException {
    private final HttpStatus status;
    private final ApiResponse<Void> response;

    public ApiException(HttpStatus status, String code, String message, List<ApiResponse.FieldError> errors) {
        super(message);
        this.status = status;
        this.response = ApiResponse.failure(code, message, errors);
    }

    public static ApiException validationFailed(List<ApiResponse.FieldError> errors) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "请求参数有误", errors);
    }

    HttpStatus status() {
        return status;
    }

    ApiResponse<Void> response() {
        return response;
    }
}
