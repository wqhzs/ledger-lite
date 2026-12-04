package com.ledgerlite.modules.account;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

@TableName("account")
class Account {
    @TableId(type = IdType.AUTO)
    private Long id;
    private final String accountName;
    private final String passwordHash;
    private final LocalDateTime createdAt;
    private final LocalDateTime updatedAt;

    Account(String accountName, String passwordHash, LocalDateTime now) {
        this.accountName = accountName;
        this.passwordHash = passwordHash;
        this.createdAt = now;
        this.updatedAt = now;
    }

    Long getId() {
        return id;
    }
}
