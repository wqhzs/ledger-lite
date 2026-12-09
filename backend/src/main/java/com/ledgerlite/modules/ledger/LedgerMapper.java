package com.ledgerlite.modules.ledger;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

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

    @Select("""
            SELECT id, name, created_at AS createdAt FROM ledger
            WHERE id = #{ledgerId} AND account_id = #{accountId} AND deleted_at IS NULL
            """)
    LedgerRow findActiveLedger(@Param("accountId") long accountId, @Param("ledgerId") long ledgerId);

    @Select("""
            SELECT id, name, created_at AS createdAt
            FROM ledger
            WHERE id = #{ledgerId} AND account_id = #{accountId} AND deleted_at IS NULL
            FOR UPDATE
            """)
    LedgerRow lockActiveLedger(@Param("accountId") long accountId, @Param("ledgerId") long ledgerId);

    @Update("UPDATE ledger SET name = #{name}, updated_at = #{now} WHERE id = #{ledgerId}")
    void updateName(@Param("ledgerId") long ledgerId, @Param("name") String name, @Param("now") LocalDateTime now);

    @Update("UPDATE ledger SET deleted_at = #{now}, updated_at = #{now} WHERE id = #{ledgerId}")
    void markDeleted(@Param("ledgerId") long ledgerId, @Param("now") LocalDateTime now);

    record LedgerRow(long id, String name, LocalDateTime createdAt) {
    }
}
