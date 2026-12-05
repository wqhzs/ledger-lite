package com.ledgerlite.security;

import com.ledgerlite.modules.account.AccountPrincipal;
import com.ledgerlite.modules.account.AccountService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.dao.DataAccessException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.util.WebUtils;

import java.io.IOException;
import java.util.List;

public class SessionAuthenticationFilter extends OncePerRequestFilter {
    private final SessionTokens tokens;
    private final AccountService accounts;
    private final HandlerExceptionResolver errors;

    public SessionAuthenticationFilter(SessionTokens tokens, AccountService accounts, HandlerExceptionResolver errors) {
        this.tokens = tokens;
        this.accounts = accounts;
        this.errors = errors;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var cookie = WebUtils.getCookie(request, SessionTokens.COOKIE_NAME);
        var sessionId = cookie == null ? null : tokens.readSessionId(cookie.getValue());
        if (sessionId != null) {
            // 验签成功后仍需查库，才能即时识别已撤销会话或已注销账号。
            AccountPrincipal account;
            try {
                account = accounts.findActiveAccount(sessionId);
            } catch (DataAccessException exception) {
                // 过滤器在控制器之前执行，交给统一异常处理生成服务错误响应。
                errors.resolveException(request, response, null, exception);
                return;
            }
            if (account != null) {
                var context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(account, null, List.of()));
                SecurityContextHolder.setContext(context);
            }
        }
        chain.doFilter(request, response);
    }
}
