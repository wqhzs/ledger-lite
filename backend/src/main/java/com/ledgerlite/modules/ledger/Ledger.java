package com.ledgerlite.modules.ledger;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

@TableName("ledger")
class Ledger {
    @TableId(type = IdType.AUTO)
    private Long id;
    private final long accountId;
    private final String name;
    private final LocalDateTime createdAt;
    private final LocalDateTime updatedAt;

    Ledger(long accountId, String name, LocalDateTime now) {
        this.accountId = accountId;
        this.name = name;
        this.createdAt = now;
        this.updatedAt = now;
    }

    Long getId() {
        return id;
    }
}
