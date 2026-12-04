package com.ledgerlite.modules.account;

import com.ledgerlite.common.api.ApiException;
import com.ledgerlite.common.api.ApiResponse.FieldError;
import com.ledgerlite.security.SessionTokens;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
public class AccountService {
    private static final Duration SESSION_LIFETIME = Duration.ofDays(30);

    private final AccountMapper accounts;
    private final LoginSessionMapper sessions;
    private final PasswordEncoder passwordEncoder;
    private final SessionTokens tokens;

    AccountService(AccountMapper accounts, LoginSessionMapper sessions, PasswordEncoder passwordEncoder,
                   SessionTokens tokens) {
        this.accounts = accounts;
        this.sessions = sessions;
        this.passwordEncoder = passwordEncoder;
        this.tokens = tokens;
    }

    @Transactional
    public RegisteredAccount register(Registration registration) {
        String passwordHash = passwordEncoder.encode(registration.password());
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        LocalDateTime createdAt = LocalDateTime.ofInstant(now, ZoneOffset.UTC);
        var account = new Account(registration.accountName(), passwordHash, createdAt);
        try {
            accounts.insert(account);
        } catch (DuplicateKeyException exception) {
            String message = "该账号已被注册，请更换账号";
            throw new ApiException(HttpStatus.CONFLICT, "ACCOUNT_NAME_TAKEN", message,
                    List.of(new FieldError("accountName", "ALREADY_EXISTS", message)));
        }

        UUID sessionId = UUID.randomUUID();
        Instant expiresAt = now.plus(SESSION_LIFETIME);
        sessions.insertSession(account.getId(), SessionTokens.toBytes(sessionId), createdAt,
                LocalDateTime.ofInstant(expiresAt, ZoneOffset.UTC));
        return new RegisteredAccount(registration.accountName(), tokens.issue(sessionId, now, expiresAt), expiresAt);
    }

    public AccountPrincipal findActiveAccount(UUID sessionId) {
        return sessions.findActiveAccount(SessionTokens.toBytes(sessionId));
    }

    record RegisteredAccount(String accountName, String token, Instant expiresAt) {
    }
}
