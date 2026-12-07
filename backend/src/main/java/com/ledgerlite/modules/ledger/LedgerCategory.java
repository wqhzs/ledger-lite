package com.ledgerlite.modules.ledger;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

@TableName("category")
class LedgerCategory {
    @TableId(type = IdType.AUTO)
    private Long id;
    private final long ledgerId;
    private final Long parentCategoryId;
    private final int entryType;
    private final String name;
    private final LocalDateTime createdAt;
    private final LocalDateTime updatedAt;

    LedgerCategory(long ledgerId, Long parentCategoryId, int entryType, String name, LocalDateTime now) {
        this.ledgerId = ledgerId;
        this.parentCategoryId = parentCategoryId;
        this.entryType = entryType;
        this.name = name;
        this.createdAt = now;
        this.updatedAt = now;
    }

    Long getId() {
        return id;
    }
}
