package com.ledgerlite.modules.account;

import com.ledgerlite.common.api.ApiException;
import com.ledgerlite.common.api.ApiResponse.FieldError;
import com.ledgerlite.security.SessionTokens;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class AccountService {
    private static final Duration SESSION_LIFETIME = Duration.ofDays(30);
    private static final Duration LOGIN_LOCK_DURATION = Duration.ofMinutes(15);
    private static final int MAX_LOGIN_FAILURES = 5;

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

    // 账号和首个会话必须同成同败，避免注册失败后账号名已被占用。
    @Transactional
    public SignedInAccount register(Registration registration) {
        String passwordHash = passwordEncoder.encode(registration.password());
        // JWT 的时间声明精确到秒，数据库会话也用同一个 UTC 时间点计算有效期。
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        LocalDateTime createdAt = LocalDateTime.ofInstant(now, ZoneOffset.UTC);
        var account = new Account(registration.accountName(), passwordHash, createdAt);
        try {
            accounts.insert(account);
        } catch (DuplicateKeyException exception) {
            // 由数据库唯一约束处理并发重名，保留用户输入的账号名大小写。
            String message = "该账号已被注册，请更换账号";
            throw new ApiException(HttpStatus.CONFLICT, "ACCOUNT_NAME_TAKEN", message,
                    List.of(new FieldError("accountName", "ALREADY_EXISTS", message)));
        }

        return openSession(account.getId(), registration.accountName(), now);
    }

    // 密码错误要提交失败计数，其他异常仍回滚整笔事务。
    @Transactional(noRollbackFor = LoginRejectedException.class)
    public SignedInAccount login(AccountCredentials credentials) {
        // 锁定账号行，让多个设备对同一账号的尝试按顺序更新计数。
        var account = accounts.findForLogin(credentials.accountName().toLowerCase(Locale.ROOT));
        if (account == null) {
            throw new LoginRejectedException("ACCOUNT_NOT_FOUND", "账号不存在");
        }
        if (account.cancelledAt() != null) {
            throw new LoginRejectedException("ACCOUNT_UNAVAILABLE", "该账号已注销");
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        if (account.lockedUntil() != null && now.isBefore(account.lockedUntil())) {
            long remaining = Duration.between(now, account.lockedUntil()).plusNanos(999_999_999).toSeconds();
            throw new LoginRejectedException(remaining);
        }

        boolean matches = passwordEncoder.matches(credentials.password(), account.passwordHash());
        Instant checkedAt = Instant.now();
        LocalDateTime updatedAt = LocalDateTime.ofInstant(checkedAt, ZoneOffset.UTC);
        if (matches) {
            if (account.failedLoginCount() > 0) {
                accounts.updateLoginFailures(account.id(), 0, null, updatedAt);
            }
            return openSession(account.id(), account.accountName(), checkedAt.truncatedTo(ChronoUnit.SECONDS));
        }

        // 上一次锁定到期后，从第一次失败重新计数。
        int failures = account.lockedUntil() == null ? account.failedLoginCount() + 1 : 1;
        LocalDateTime lockedUntil = failures == MAX_LOGIN_FAILURES ? updatedAt.plus(LOGIN_LOCK_DURATION) : null;
        accounts.updateLoginFailures(account.id(), failures, lockedUntil, updatedAt);
        if (lockedUntil != null) {
            throw new LoginRejectedException(LOGIN_LOCK_DURATION.toSeconds());
        }
        throw new LoginRejectedException("INVALID_PASSWORD", "密码错误");
    }

    private SignedInAccount openSession(long accountId, String accountName, Instant now) {
        UUID sessionId = UUID.randomUUID();
        Instant expiresAt = now.plus(SESSION_LIFETIME);
        sessions.insertSession(accountId, SessionTokens.toBytes(sessionId), LocalDateTime.ofInstant(now, ZoneOffset.UTC),
                LocalDateTime.ofInstant(expiresAt, ZoneOffset.UTC));
        return new SignedInAccount(accountName, tokens.issue(sessionId, now, expiresAt), expiresAt);
    }

    public AccountPrincipal findActiveAccount(UUID sessionId) {
        var account = sessions.findActiveAccount(SessionTokens.toBytes(sessionId));
        return account == null ? null : new AccountPrincipal(account.accountId(), account.accountName(), sessionId);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public boolean lockForLedgerCleanup(long accountId) {
        // 清理任务无需会话，仍先锁账号再锁账本。
        return accounts.lockForLedgerCleanup(accountId) != null;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void requireActiveSessionForWrite(AccountPrincipal account) {
        // 持有账号共享锁直到业务提交，与会话撤销和账号状态更新互斥。
        if (accounts.lockActiveForWrite(account.accountId()) == null
                || sessions.lockActiveSession(account.accountId(), SessionTokens.toBytes(account.sessionId())) == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED", "请先登录", List.of());
        }
    }

    @Transactional
    public void logout(AccountPrincipal account) {
        // 与登录及其他会话变更使用相同的锁顺序，先锁账号，再撤销当前会话。
        if (accounts.lockById(account.accountId()) != null) {
            sessions.revokeSession(account.accountId(), SessionTokens.toBytes(account.sessionId()));
        }
    }

    @Transactional
    public void changePassword(AccountPrincipal account, PasswordChange change) {
        byte[] tokenId = verifyCurrentPassword(account, change.currentPassword());
        accounts.updatePassword(account.accountId(), passwordEncoder.encode(change.newPassword()));
        sessions.revokeAccountSessions(account.accountId(), tokenId);
    }

    @Transactional
    public void cancelAccount(AccountPrincipal account, String currentPassword) {
        verifyCurrentPassword(account, currentPassword);
        accounts.markCancelled(account.accountId());
        sessions.revokeAccountSessions(account.accountId(), null);
    }

    private byte[] verifyCurrentPassword(AccountPrincipal account, String currentPassword) {
        // 获取账号排他锁后重新校验会话，避免已被其他请求撤销的会话继续修改账号。
        String passwordHash = accounts.lockCurrentPasswordHash(account.accountId());
        byte[] tokenId = SessionTokens.toBytes(account.sessionId());
        if (passwordHash == null || sessions.lockActiveSession(account.accountId(), tokenId) == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED", "请先登录", List.of());
        }
        if (!passwordEncoder.matches(currentPassword, passwordHash)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "CURRENT_PASSWORD_INVALID", "当前密码错误", List.of());
        }
        return tokenId;
    }

    record SignedInAccount(String accountName, String token, Instant expiresAt) {
    }
}
