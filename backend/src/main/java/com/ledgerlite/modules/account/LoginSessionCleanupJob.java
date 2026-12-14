package com.ledgerlite.modules.account;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;

@Component
class LoginSessionCleanupJob {
    private static final Logger LOGGER = LoggerFactory.getLogger(LoginSessionCleanupJob.class);
    private static final int BATCH_SIZE = 500;

    private final LoginSessionMapper sessions;
    private final TransactionTemplate transactions;

    LoginSessionCleanupJob(LoginSessionMapper sessions, TransactionTemplate transactions) {
        this.sessions = sessions;
        this.transactions = transactions;
    }

    @Scheduled(cron = "0 10 * * * *", zone = "UTC")
    void cleanInvalidSessions() {
        cleanInvalidSessionsAt(LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS));
    }

    void cleanInvalidSessionsAt(LocalDateTime cutoff) {
        cleanBatches(cutoff, "expired", sessions::findExpiredIds, sessions::deleteExpired);
        cleanBatches(cutoff, "revoked", sessions::findRevokedIds, sessions::deleteRevoked);
    }

    private void cleanBatches(LocalDateTime cutoff, String sessionState,
                              BiFunction<LocalDateTime, Integer, List<Long>> findIds,
                              BiConsumer<LocalDateTime, List<Long>> delete) {
        try {
            int candidates;
            do {
                // 每批独立提交。上一批已移除，下一批仍从满足条件的首行开始读。
                candidates = transactions.execute(status -> {
                    List<Long> ids = findIds.apply(cutoff, BATCH_SIZE);
                    if (!ids.isEmpty()) {
                        delete.accept(cutoff, ids);
                    }
                    return ids.size();
                });
            } while (candidates == BATCH_SIZE);
        } catch (RuntimeException failure) {
            LOGGER.error("Failed to clean {} login sessions; will retry on the next run", sessionState, failure);
        }
    }
}
