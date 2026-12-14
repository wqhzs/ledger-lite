package com.ledgerlite.modules.account;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
interface LoginSessionMapper {
    @Insert("""
            INSERT INTO login_session (account_id, session_token_id, created_at, expires_at)
            VALUES (#{accountId}, #{tokenId}, #{createdAt}, #{expiresAt})
            """)
    void insertSession(@Param("accountId") long accountId, @Param("tokenId") byte[] tokenId,
                       @Param("createdAt") LocalDateTime createdAt, @Param("expiresAt") LocalDateTime expiresAt);

    // 在同一次查询中检查会话撤销、过期和账号注销状态。
    @Select("""
            SELECT account.id AS accountId, account.account_name AS accountName
            FROM login_session
            JOIN account ON account.id = login_session.account_id
            WHERE login_session.session_token_id = #{tokenId}
              AND login_session.revoked_at IS NULL
              AND login_session.expires_at > UTC_TIMESTAMP(6)
              AND account.cancelled_at IS NULL
            """)
    ActiveAccount findActiveAccount(@Param("tokenId") byte[] tokenId);

    @Select("""
            SELECT id FROM login_session
            WHERE session_token_id = #{tokenId} AND account_id = #{accountId}
              AND revoked_at IS NULL AND expires_at > UTC_TIMESTAMP(6)
            FOR SHARE
            """)
    Long lockActiveSession(@Param("accountId") long accountId, @Param("tokenId") byte[] tokenId);

    @Update("""
            UPDATE login_session SET revoked_at = UTC_TIMESTAMP(6)
            WHERE account_id = #{accountId} AND session_token_id = #{tokenId} AND revoked_at IS NULL
            """)
    void revokeSession(@Param("accountId") long accountId, @Param("tokenId") byte[] tokenId);

    @Update("""
            <script>
            UPDATE login_session SET revoked_at = UTC_TIMESTAMP(6)
            WHERE account_id = #{accountId} AND revoked_at IS NULL
            <if test="keepToken != null">
              AND session_token_id != #{keepToken}
            </if>
            </script>
            """)
    void revokeAccountSessions(@Param("accountId") long accountId, @Param("keepToken") byte[] keepToken);

    @Delete("DELETE FROM login_session WHERE account_id = #{accountId}")
    void deleteAccountSessions(@Param("accountId") long accountId);

    @Select("""
            SELECT id FROM login_session
            WHERE expires_at <= #{cutoff}
            ORDER BY expires_at, id
            LIMIT #{limit}
            """)
    List<Long> findExpiredIds(@Param("cutoff") LocalDateTime cutoff, @Param("limit") int limit);

    @Select("""
            SELECT id FROM login_session
            WHERE revoked_at <= #{cutoff}
            ORDER BY revoked_at, id
            LIMIT #{limit}
            """)
    List<Long> findRevokedIds(@Param("cutoff") LocalDateTime cutoff, @Param("limit") int limit);

    // 删除时复核本轮截止时间。已被其他清理操作删除的 ID 不影响当前批次。
    @Delete("""
            <script>
            DELETE FROM login_session WHERE expires_at &lt;= #{cutoff} AND id IN
            <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
            </script>
            """)
    void deleteExpired(@Param("cutoff") LocalDateTime cutoff, @Param("ids") List<Long> ids);

    @Delete("""
            <script>
            DELETE FROM login_session WHERE revoked_at &lt;= #{cutoff} AND id IN
            <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
            </script>
            """)
    void deleteRevoked(@Param("cutoff") LocalDateTime cutoff, @Param("ids") List<Long> ids);

    record ActiveAccount(long accountId, String accountName) {
    }
}
