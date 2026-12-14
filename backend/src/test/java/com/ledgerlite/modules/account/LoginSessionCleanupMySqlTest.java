package com.ledgerlite.modules.account;

import com.ledgerlite.security.SessionTokens;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.Trigger;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ScheduledFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 使用已加载 scripts/sql/schema.sql 的独立测试库。
@EnabledIfEnvironmentVariable(named = "LEDGER_TEST_SESSION_DB_URL", matches = ".+")
@SpringBootTest
@AutoConfigureMockMvc
@Import(LoginSessionCleanupMySqlTest.TestScheduler.class)
class LoginSessionCleanupMySqlTest {
    @Autowired
    LoginSessionCleanupJob cleanup;

    @Autowired
    LoginSessionMapper sessions;

    @Autowired
    JdbcTemplate database;

    @Autowired
    SessionTokens tokens;

    @Autowired
    MockMvc web;

    @TestConfiguration(proxyBeanMethods = false)
    static class TestScheduler {
        @Bean
        ThreadPoolTaskScheduler taskScheduler() {
            return new ThreadPoolTaskScheduler() {
                @Override
                public ScheduledFuture<?> schedule(Runnable task, Trigger trigger) {
                    // 测试使用固定截止时间手动运行任务，避免后台调度干扰断言。
                    return null;
                }
            };
        }
    }

    @DynamicPropertySource
    static void testDatabase(DynamicPropertyRegistry registry) {
        byte[] signingKey = new byte[32];
        new SecureRandom().nextBytes(signingKey);
        registry.add("ledger.security.jwt-signing-key", () -> Base64.getEncoder().encodeToString(signingKey));
        registry.add("spring.datasource.url", () -> System.getenv("LEDGER_TEST_SESSION_DB_URL"));
        registry.add("spring.datasource.username", () -> System.getenv("LEDGER_TEST_SESSION_DB_USER"));
        registry.add("spring.datasource.password", () -> System.getenv("LEDGER_TEST_SESSION_DB_PASSWORD"));
    }

    @Test
    void purgesOnlyInvalidSessionsAcrossBatchesAndKeepsAuthenticationWorking() throws Exception {
        LocalDateTime cutoff = LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
        LocalDateTime created = cutoff.minusDays(2);
        LocalDateTime expiresLater = cutoff.plusDays(1);
        String accountName = "test_" + UUID.randomUUID().toString().substring(0, 8);
        database.update("INSERT INTO account (account_name, password_hash, created_at, updated_at) VALUES (?, ?, ?, ?)",
                accountName, "fixture", created, created);
        long accountId = database.queryForObject("SELECT id FROM account WHERE account_name = ?", Long.class, accountName);
        UUID active = UUID.randomUUID();
        UUID expired = UUID.randomUUID();
        UUID revoked = UUID.randomUUID();
        var rows = new ArrayList<Object[]>();
        rows.add(session(accountId, active, created, expiresLater, null));
        rows.add(session(accountId, expired, created, cutoff, null));
        rows.add(session(accountId, revoked, created, expiresLater, cutoff));
        rows.add(session(accountId, UUID.randomUUID(), created, cutoff.minusSeconds(1), cutoff.minusSeconds(1)));
        rows.add(session(accountId, UUID.randomUUID(), created, expiresLater, cutoff.plus(1, ChronoUnit.MICROS)));
        for (int index = 0; index < 501; index++) {
            rows.add(session(accountId, UUID.randomUUID(), created, cutoff.minusSeconds(1), null));
            rows.add(session(accountId, UUID.randomUUID(), created, expiresLater, cutoff.minusSeconds(1)));
        }
        database.batchUpdate("""
                INSERT INTO login_session (account_id, session_token_id, created_at, expires_at, revoked_at)
                VALUES (?, ?, ?, ?, ?)
                """, rows);

        assertAuthentication(active, expired, revoked);
        long activeId = database.queryForObject("SELECT id FROM login_session WHERE session_token_id = ?",
                Long.class, SessionTokens.toBytes(active));
        // 即使误传仍有效的候选 ID，删除语句也必须重新核验条件。
        sessions.deleteExpired(cutoff, List.of(activeId));
        sessions.deleteRevoked(cutoff, List.of(activeId));

        cleanup.cleanInvalidSessionsAt(cutoff);
        assertEquals(2L, countSessions(accountId));
        assertAuthentication(active, expired, revoked);
        cleanup.cleanInvalidSessionsAt(cutoff);
        assertEquals(2L, countSessions(accountId));
        cleanup.cleanInvalidSessionsAt(cutoff.plus(1, ChronoUnit.MICROS));
        assertEquals(1L, countSessions(accountId));
    }

    private long countSessions(long accountId) {
        return database.queryForObject("SELECT COUNT(*) FROM login_session WHERE account_id = ?", Long.class, accountId);
    }

    private void assertAuthentication(UUID active, UUID expired, UUID revoked) throws Exception {
        web.perform(get("/api/accounts/me").cookie(cookie(active))).andExpect(status().isOk());
        web.perform(get("/api/accounts/me").cookie(cookie(expired))).andExpect(status().isUnauthorized());
        web.perform(get("/api/accounts/me").cookie(cookie(revoked))).andExpect(status().isUnauthorized());
    }

    private Cookie cookie(UUID id) {
        Instant now = Instant.now();
        String token = tokens.issue(id, now.minusSeconds(60), now.plusSeconds(60));
        return new Cookie(tokens.cookie(token, now.plusSeconds(60)).getName(), token);
    }

    private static Object[] session(long accountId, UUID id, LocalDateTime created, LocalDateTime expiry,
                                    LocalDateTime revoked) {
        return new Object[]{accountId, SessionTokens.toBytes(id), created, expiry, revoked};
    }
}
