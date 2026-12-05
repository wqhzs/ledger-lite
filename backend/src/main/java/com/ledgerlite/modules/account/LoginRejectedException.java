package com.ledgerlite.modules.account;

import com.ledgerlite.common.api.ApiException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

import java.util.List;

final class LoginRejectedException extends ApiException {
    LoginRejectedException(String code, String message) {
        super(HttpStatus.UNAUTHORIZED, code, message, List.of());
    }

    LoginRejectedException(long retryAfterSeconds) {
        super(HttpStatus.TOO_MANY_REQUESTS, "ACCOUNT_LOCKED", "账号已锁定，请稍后重试", List.of(),
                retryHeader(retryAfterSeconds));
    }

    private static HttpHeaders retryHeader(long seconds) {
        var headers = new HttpHeaders();
        headers.set(HttpHeaders.RETRY_AFTER, Long.toString(seconds));
        return headers;
    }
}
