package com.ledgerlite.modules.account;

import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.lang.reflect.Proxy;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LoginSessionCleanupJobTest {
    @Test
    void failedExpiredBatchRollsBackAndRevokedSessionsAreStillCleaned() {
        LocalDateTime cutoff = LocalDateTime.of(2026, 12, 14, 7, 10);
        var events = new ArrayList<String>();
        var sessions = (LoginSessionMapper) Proxy.newProxyInstance(LoginSessionMapper.class.getClassLoader(),
                new Class<?>[]{LoginSessionMapper.class}, (proxy, method, arguments) -> {
                    assertEquals(cutoff, arguments[0]);
                    events.add(method.getName());
                    return switch (method.getName()) {
                        case "findExpiredIds" -> List.of(1L);
                        case "findRevokedIds" -> List.of(2L);
                        case "deleteExpired" -> throw new CannotAcquireLockException("test lock conflict");
                        case "deleteRevoked" -> null;
                        default -> throw new AssertionError(method);
                    };
                });
        var manager = new PlatformTransactionManager() {
            @Override
            public TransactionStatus getTransaction(TransactionDefinition definition) {
                events.add("begin");
                return new SimpleTransactionStatus();
            }

            @Override
            public void commit(TransactionStatus status) {
                events.add("commit");
            }

            @Override
            public void rollback(TransactionStatus status) {
                events.add("rollback");
            }
        };

        var job = new LoginSessionCleanupJob(sessions, new TransactionTemplate(manager));
        job.cleanInvalidSessionsAt(cutoff);

        assertEquals(List.of("begin", "findExpiredIds", "deleteExpired", "rollback",
                "begin", "findRevokedIds", "deleteRevoked", "commit"), events);
    }
}
