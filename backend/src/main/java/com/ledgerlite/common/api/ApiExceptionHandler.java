package com.ledgerlite.common.api;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {
    private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ApiResponse<Void>> handleApiException(ApiException exception) {
        return ResponseEntity.status(exception.status()).headers(exception.headers()).body(exception.response());
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception exception) {
        LOG.error("Unexpected API error: {}", exception.getClass().getName());
        return ResponseEntity.internalServerError().body(ApiResponse.failure("INTERNAL_ERROR", "服务暂时不可用"));
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception exception, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request
    ) {
        ApiResponse<Void> response = switch (status.value()) {
            case 400 -> ApiResponse.failure("VALIDATION_FAILED", "请求参数有误");
            case 404 -> ApiResponse.failure("RESOURCE_NOT_FOUND", "资源不存在");
            case 405 -> ApiResponse.failure("METHOD_NOT_ALLOWED", "请求方法不受支持");
            case 413 -> ApiResponse.failure("PAYLOAD_TOO_LARGE", "请求体过大");
            case 415 -> ApiResponse.failure("UNSUPPORTED_MEDIA_TYPE", "请求应使用 JSON 格式");
            default -> ApiResponse.failure("INTERNAL_ERROR", "服务暂时不可用");
        };
        return super.handleExceptionInternal(exception, response, headers, status, request);
    }
}
