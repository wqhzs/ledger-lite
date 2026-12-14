package com.ledgerlite.modules.ledger;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Delete;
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

    @Select("""
            SELECT id, name, created_at, deleted_at
            FROM ledger
            WHERE account_id = #{accountId} AND deleted_at > #{cutoff}
            ORDER BY deleted_at DESC, id DESC
            """)
    List<TrashedLedgerRow> findTrashedByAccount(long accountId, LocalDateTime cutoff);

    @Select("""
            SELECT id, name, created_at, deleted_at
            FROM ledger
            WHERE id = #{ledgerId} AND account_id = #{accountId} AND deleted_at IS NOT NULL
            FOR UPDATE
            """)
    TrashedLedgerRow lockTrashedLedger(long accountId, long ledgerId);

    @Update("UPDATE ledger SET deleted_at = NULL, updated_at = #{now} WHERE id = #{ledgerId}")
    void restore(long ledgerId, LocalDateTime now);

    @Select("""
            <script>
            SELECT id, account_id, deleted_at FROM ledger
            WHERE deleted_at &lt;= #{cutoff}
            <if test="after != null">
              AND (deleted_at &gt; #{after.deletedAt}
                OR (deleted_at = #{after.deletedAt} AND id &gt; #{after.id}))
            </if>
            ORDER BY deleted_at, id
            LIMIT #{batchSize}
            </script>
            """)
    List<ExpiredLedger> findExpired(LocalDateTime cutoff, ExpiredLedger after, int batchSize);

    @Delete("DELETE FROM ledger_entry WHERE ledger_id = #{ledgerId}")
    void deleteAllEntries(long ledgerId);

    @Delete("DELETE FROM category WHERE ledger_id = #{ledgerId}")
    void deleteAllCategories(long ledgerId);

    @Delete("DELETE FROM ledger WHERE id = #{ledgerId}")
    void deleteLedger(long ledgerId);

    @Delete("""
            DELETE le FROM ledger_entry le
            JOIN ledger ON ledger.id = le.ledger_id
            WHERE ledger.account_id = #{accountId}
            """)
    void deleteEntriesForAccount(@Param("accountId") long accountId);

    @Delete("""
            DELETE category FROM category
            JOIN ledger ON ledger.id = category.ledger_id
            WHERE ledger.account_id = #{accountId}
            """)
    void deleteCategoriesForAccount(@Param("accountId") long accountId);

    @Delete("DELETE FROM ledger WHERE account_id = #{accountId}")
    void deleteLedgersForAccount(@Param("accountId") long accountId);

    record LedgerRow(long id, String name, LocalDateTime createdAt) {
    }

    record TrashedLedgerRow(long id, String name, LocalDateTime createdAt, LocalDateTime deletedAt) {
    }

    record ExpiredLedger(long id, long accountId, LocalDateTime deletedAt) {
    }
}
