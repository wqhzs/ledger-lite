package com.ledgerlite.modules.account;

import com.ledgerlite.modules.account.AccountMapper.CancelledAccount;
import com.ledgerlite.modules.ledger.LedgerService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Component
class AccountCleanupJob {
    private static final Logger LOGGER = LoggerFactory.getLogger(AccountCleanupJob.class);
    private static final int BATCH_SIZE = 100;
    private static final int CANCELLATION_RETENTION_DAYS = 30;

    private final AccountMapper accounts;
    private final LoginSessionMapper sessions;
    private final LedgerService ledgers;
    private final TransactionTemplate transactions;

    AccountCleanupJob(AccountMapper accounts, LoginSessionMapper sessions, LedgerService ledgers,
                      TransactionTemplate transactions) {
        this.accounts = accounts;
        this.sessions = sessions;
        this.ledgers = ledgers;
        this.transactions = transactions;
    }

    @Scheduled(cron = "0 0 * * * *", zone = "UTC")
    void cleanExpiredAccounts() {
        LocalDateTime cutoff = LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS)
                .minusDays(CANCELLATION_RETENTION_DAYS);
        CancelledAccount after = null;
        List<CancelledAccount> batch;
        do {
            batch = accounts.findExpired(cutoff, after, BATCH_SIZE);
            for (CancelledAccount account : batch) {
                try {
                    transactions.executeWithoutResult(status -> purgeIfExpired(account.id(), cutoff));
                } catch (RuntimeException failure) {
                    LOGGER.error("Failed to purge expired account {}", account.id(), failure);
                }
                after = account;
            }
        } while (batch.size() == BATCH_SIZE);
    }

    private void purgeIfExpired(long accountId, LocalDateTime cutoff) {
        // 每个账号独立提交，持锁复核到期后再清理，失败的账号留待下一轮。
        LocalDateTime cancelledAt = accounts.lockCancellationTime(accountId);
        if (cancelledAt == null || cancelledAt.isAfter(cutoff)) return;
        sessions.deleteAccountSessions(accountId);
        ledgers.purgeAccountLedgers(accountId);
        accounts.deleteById(accountId);
    }
}
