package com.ledgerlite.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ledgerlite.common.api.ApiResponse;
import com.ledgerlite.modules.account.AccountService;
import com.ledgerlite.security.SessionAuthenticationFilter;
import com.ledgerlite.security.SessionTokens;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.session.SessionManagementFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestHandler;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.function.Supplier;

@Configuration(proxyBeanMethods = false)
public class SecurityConfig {
    @Bean
    CsrfTokenRepository csrfTokenRepository(@Value("${ledger.security.secure-cookies}") boolean secureCookies) {
        // 浏览器自动携带 HttpOnly Cookie，前端从初始化接口取得掩码后的值并通过请求头提交。
        CookieCsrfTokenRepository csrfTokens = new CookieCsrfTokenRepository();
        csrfTokens.setCookieName("LEDGER-CSRF");
        csrfTokens.setHeaderName("X-CSRF-Token");
        csrfTokens.setCookieCustomizer(cookie -> cookie
                .path("/api")
                .httpOnly(true)
                .sameSite("Lax")
                .secure(secureCookies));
        return csrfTokens;
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    }

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            ObjectMapper objectMapper,
            CsrfTokenRepository csrfTokens,
            SessionTokens tokens,
            AccountService accounts,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver
    ) throws Exception {
        return http
                // 还原已有 Cookie 的身份不触发重新登录，CSRF 凭证只在成功建立新会话时轮换。
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .csrf(csrf -> csrf.csrfTokenRepository(csrfTokens)
                        .csrfTokenRequestHandler(new HeaderCsrfTokenRequestHandler()))
                // 恢复已有身份放在会话管理之后，避免被当作新登录而清除 CSRF Cookie。
                .addFilterAfter(new SessionAuthenticationFilter(tokens, accounts, exceptionResolver),
                        SessionManagementFilter.class)
                // 允许匿名注册和登录，提交请求仍须通过 CSRF 校验。
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers(HttpMethod.GET, "/api/csrf-token").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/accounts").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/sessions").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, exception) -> writeError(
                                response, objectMapper, 401, "AUTH_REQUIRED", "请先登录"))
                        .accessDeniedHandler((request, response, exception) -> {
                            if (exception instanceof CsrfException) {
                                writeError(response, objectMapper, 403, "CSRF_INVALID", "安全凭证失效，请重试");
                            } else {
                                writeError(response, objectMapper, 404, "RESOURCE_NOT_FOUND", "资源不存在");
                            }
                        }))
                .build();
    }

    private static void writeError(
            HttpServletResponse response, ObjectMapper objectMapper, int status, String code, String message
    ) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setHeader("Cache-Control", "no-store");
        objectMapper.writeValue(response.getOutputStream(), ApiResponse.failure(code, message));
    }

    // 保留 Spring Security 的令牌掩码，并将提交方式限制为约定的请求头。
    private static final class HeaderCsrfTokenRequestHandler implements CsrfTokenRequestHandler {
        private final XorCsrfTokenRequestAttributeHandler maskedTokens = new XorCsrfTokenRequestAttributeHandler();

        @Override
        public void handle(HttpServletRequest request, HttpServletResponse response, Supplier<CsrfToken> token) {
            maskedTokens.handle(request, response, token);
        }

        @Override
        public String resolveCsrfTokenValue(HttpServletRequest request, CsrfToken token) {
            if (request.getHeader(token.getHeaderName()) == null) {
                return null;
            }
            return maskedTokens.resolveCsrfTokenValue(request, token);
        }
    }
}
