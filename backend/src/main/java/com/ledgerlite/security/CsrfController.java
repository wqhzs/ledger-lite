package com.ledgerlite.security;

import com.ledgerlite.common.api.ApiResponse;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CsrfController {
    @GetMapping("/api/csrf-token")
    public ApiResponse<CsrfPayload> initialize(CsrfToken token) {
        return ApiResponse.success(new CsrfPayload(token.getToken()));
    }

    public record CsrfPayload(String csrfToken) {
    }
}
