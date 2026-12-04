package com.ledgerlite.modules.account;

import com.fasterxml.jackson.databind.JsonNode;
import com.ledgerlite.common.api.ApiResponse;
import com.ledgerlite.security.SessionTokens;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/accounts")
public class AccountController {
    private final AccountService accounts;
    private final SessionTokens tokens;
    private final CsrfTokenRepository csrfTokens;

    AccountController(AccountService accounts, SessionTokens tokens, CsrfTokenRepository csrfTokens) {
        this.accounts = accounts;
        this.tokens = tokens;
        this.csrfTokens = csrfTokens;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AccountView> register(@RequestBody JsonNode body, HttpServletRequest request,
                                             HttpServletResponse response) {
        var registered = accounts.register(Registration.parse(body));
        response.addHeader(HttpHeaders.SET_COOKIE, tokens.cookie(registered.token(), registered.expiresAt()).toString());
        csrfTokens.saveToken(null, request, response);
        return ApiResponse.success(new AccountView(registered.accountName()));
    }

    @GetMapping("/me")
    public ApiResponse<AccountView> currentAccount(@AuthenticationPrincipal AccountPrincipal account) {
        return ApiResponse.success(new AccountView(account.accountName()));
    }

    public record AccountView(String accountName) {
    }
}
