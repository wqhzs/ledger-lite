package com.ledgerlite.modules.ledger;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
interface LedgerMapper {
    @Select("""
            SELECT id, name, created_at AS createdAt
            FROM ledger
            WHERE account_id = #{accountId} AND deleted_at IS NULL
            ORDER BY created_at DESC, id DESC
            """)
    List<LedgerRow> findActiveByAccount(@Param("accountId") long accountId);

    record LedgerRow(long id, String name, LocalDateTime createdAt) {
    }
}
