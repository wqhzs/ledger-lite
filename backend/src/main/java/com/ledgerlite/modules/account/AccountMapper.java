package com.ledgerlite.modules.account;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
interface AccountMapper extends BaseMapper<Account> {
    @Select("""
            SELECT id, account_name, password_hash, failed_login_count, locked_until, cancelled_at
            FROM account
            WHERE account_name_key = #{accountNameKey}
            FOR UPDATE
            """)
    LoginAccount findForLogin(@Param("accountNameKey") String accountNameKey);

    @Select("SELECT id FROM account WHERE id = #{id} FOR UPDATE")
    Long lockById(@Param("id") long id);

    @Select("SELECT id FROM account WHERE id = #{id} AND cancelled_at IS NULL FOR SHARE")
    Long lockActiveForWrite(@Param("id") long id);

    @Select("SELECT id FROM account WHERE id = #{id} FOR SHARE")
    Long lockForLedgerCleanup(@Param("id") long id);

    @Select("SELECT password_hash FROM account WHERE id = #{id} AND cancelled_at IS NULL FOR UPDATE")
    String lockCurrentPasswordHash(@Param("id") long id);

    @Update("UPDATE account SET password_hash = #{hash}, updated_at = UTC_TIMESTAMP(6) WHERE id = #{id}")
    void updatePassword(@Param("id") long id, @Param("hash") String hash);

    @Update("""
            UPDATE account SET cancelled_at = UTC_TIMESTAMP(6), updated_at = UTC_TIMESTAMP(6)
            WHERE id = #{id}
            """)
    void markCancelled(@Param("id") long id);

    @Select("""
            <script>
            SELECT id, cancelled_at FROM account
            WHERE cancelled_at &lt;= #{cutoff}
            <if test="after != null">
              AND (cancelled_at &gt; #{after.cancelledAt}
                OR (cancelled_at = #{after.cancelledAt} AND id &gt; #{after.id}))
            </if>
            ORDER BY cancelled_at, id
            LIMIT #{batchSize}
            </script>
            """)
    List<CancelledAccount> findExpired(@Param("cutoff") LocalDateTime cutoff,
                                       @Param("after") CancelledAccount after, @Param("batchSize") int batchSize);

    @Select("SELECT cancelled_at FROM account WHERE id = #{id} FOR UPDATE")
    LocalDateTime lockCancellationTime(@Param("id") long id);

    @Update("""
            UPDATE account SET failed_login_count = #{count}, locked_until = #{lockedUntil}, updated_at = #{now}
            WHERE id = #{id}
            """)
    void updateLoginFailures(@Param("id") long id, @Param("count") int count,
                             @Param("lockedUntil") LocalDateTime lockedUntil, @Param("now") LocalDateTime now);

    record LoginAccount(long id, String accountName, String passwordHash, int failedLoginCount,
                        LocalDateTime lockedUntil, LocalDateTime cancelledAt) {
    }

    record CancelledAccount(long id, LocalDateTime cancelledAt) {
    }
}
