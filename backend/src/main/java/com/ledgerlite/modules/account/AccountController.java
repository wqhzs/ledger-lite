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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AccountController {
    private final AccountService accounts;
    private final SessionTokens tokens;
    private final CsrfTokenRepository csrfTokens;

    AccountController(AccountService accounts, SessionTokens tokens, CsrfTokenRepository csrfTokens) {
        this.accounts = accounts;
        this.tokens = tokens;
        this.csrfTokens = csrfTokens;
    }

    @PostMapping(path = "/api/accounts", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AccountView> register(@RequestBody JsonNode body, HttpServletRequest request,
                                             HttpServletResponse response) {
        return signedIn(accounts.register(Registration.parse(body)), request, response);
    }

    @PostMapping(path = "/api/sessions", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AccountView> login(@RequestBody JsonNode body, HttpServletRequest request,
                                          HttpServletResponse response) {
        return signedIn(accounts.login(AccountCredentials.parseLogin(body)), request, response);
    }

    private ApiResponse<AccountView> signedIn(AccountService.SignedInAccount signedIn, HttpServletRequest request,
                                               HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, tokens.cookie(signedIn.token(), signedIn.expiresAt()).toString());
        // 登录身份变更后清除旧 CSRF 凭证，由前端重新获取。
        csrfTokens.saveToken(null, request, response);
        return ApiResponse.success(new AccountView(signedIn.accountName()));
    }

    @GetMapping("/api/accounts/me")
    public ApiResponse<AccountView> currentAccount(@AuthenticationPrincipal AccountPrincipal account) {
        return ApiResponse.success(new AccountView(account.accountName()));
    }

    @DeleteMapping("/api/sessions/current")
    public ApiResponse<Void> logout(@AuthenticationPrincipal AccountPrincipal account, HttpServletRequest request,
                                    HttpServletResponse response) {
        accounts.logout(account);
        return signedOut(request, response);
    }

    @PatchMapping(path = "/api/accounts/me/password", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ApiResponse<Void> changePassword(@AuthenticationPrincipal AccountPrincipal account,
                                           @RequestBody JsonNode body) {
        accounts.changePassword(account, PasswordChange.parse(body));
        return ApiResponse.success(null);
    }

    @PostMapping(path = "/api/accounts/me/cancellation", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ApiResponse<Void> cancelAccount(@AuthenticationPrincipal AccountPrincipal account,
                                           @RequestBody JsonNode body, HttpServletRequest request,
                                           HttpServletResponse response) {
        accounts.cancelAccount(account, AccountCredentials.parseCancellation(body));
        return signedOut(request, response);
    }

    private ApiResponse<Void> signedOut(HttpServletRequest request, HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, tokens.expiredCookie().toString());
        csrfTokens.saveToken(null, request, response);
        return ApiResponse.success(null);
    }

    // 只返回页面需要显示的账号名，内部账号 ID 和会话凭证不进入 JSON 响应。
    public record AccountView(String accountName) {
    }
}
