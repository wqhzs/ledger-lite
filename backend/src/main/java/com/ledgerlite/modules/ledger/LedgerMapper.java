package com.ledgerlite.modules.ledger;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
interface LedgerMapper extends BaseMapper<Ledger> {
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
