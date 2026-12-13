package com.ledgerlite.modules.account;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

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

    @Update("""
            UPDATE account SET failed_login_count = #{count}, locked_until = #{lockedUntil}, updated_at = #{now}
            WHERE id = #{id}
            """)
    void updateLoginFailures(@Param("id") long id, @Param("count") int count,
                             @Param("lockedUntil") LocalDateTime lockedUntil, @Param("now") LocalDateTime now);

    record LoginAccount(long id, String accountName, String passwordHash, int failedLoginCount,
                        LocalDateTime lockedUntil, LocalDateTime cancelledAt) {
    }
}
