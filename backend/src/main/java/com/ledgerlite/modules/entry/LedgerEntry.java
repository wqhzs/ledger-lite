package com.ledgerlite.modules.entry;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@TableName("ledger_entry")
class LedgerEntry {
    @TableId(type = IdType.AUTO)
    private Long id;
    private final long ledgerId;
    private final long categoryId;
    private final int entryType;
    private final BigDecimal amount;
    private final long occurredAtEpochSecond;
    private final String remark;
    private final LocalDateTime createdAt;
    private final LocalDateTime updatedAt;

    LedgerEntry(long ledgerId, long categoryId, int entryType, BigDecimal amount, long occurredAtEpochSecond,
                String remark, LocalDateTime now) {
        this.ledgerId = ledgerId;
        this.categoryId = categoryId;
        this.entryType = entryType;
        this.amount = amount;
        this.occurredAtEpochSecond = occurredAtEpochSecond;
        this.remark = remark;
        this.createdAt = now;
        this.updatedAt = now;
    }

    Long getId() {
        return id;
    }
}
