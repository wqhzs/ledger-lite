package com.ledgerlite.modules.ledger;

import com.ledgerlite.modules.ledger.LedgerMapper.ExpiredLedger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

@Component
class LedgerCleanupJob {
    private static final Logger LOGGER = LoggerFactory.getLogger(LedgerCleanupJob.class);
    private static final int BATCH_SIZE = 100;

    private final LedgerMapper ledgers;
    private final LedgerService ledgerService;

    LedgerCleanupJob(LedgerMapper ledgers, LedgerService ledgerService) {
        this.ledgers = ledgers;
        this.ledgerService = ledgerService;
    }

    @Scheduled(cron = "0 0 * * * *", zone = "UTC")
    void cleanExpiredLedgers() {
        LocalDateTime cutoff = LedgerService.trashCutoff(LedgerService.utcNow());
        ExpiredLedger after = null;
        List<ExpiredLedger> batch;
        do {
            batch = ledgers.findExpired(cutoff, after, BATCH_SIZE);
            for (ExpiredLedger ledger : batch) {
                try {
                    // 每个账本独立提交，失败项下次扫描时重试。
                    ledgerService.deleteExpiredLedger(ledger.accountId(), ledger.id());
                } catch (RuntimeException failure) {
                    LOGGER.error("Failed to purge expired ledger {}", ledger.id(), failure);
                }
                after = ledger;
            }
        } while (batch.size() == BATCH_SIZE);
    }
}
