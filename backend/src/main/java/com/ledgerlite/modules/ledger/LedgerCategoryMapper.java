package com.ledgerlite.modules.ledger;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

@Mapper
interface LedgerCategoryMapper extends BaseMapper<LedgerCategory> {
    @Select("""
            SELECT id, parent_category_id AS parentCategoryId, entry_type AS entryType, name
            FROM category WHERE ledger_id = #{ledgerId} AND id = #{categoryId} AND deleted_at IS NULL
            """)
    CategoryRow findActive(@Param("ledgerId") long ledgerId, @Param("categoryId") long categoryId);

    @Update("""
            UPDATE category
            SET name = #{name}, parent_category_id = #{parentId,jdbcType=BIGINT}, updated_at = #{now}
            WHERE ledger_id = #{ledgerId} AND id = #{categoryId} AND deleted_at IS NULL
            """)
    void updateDetails(@Param("ledgerId") long ledgerId, @Param("categoryId") long categoryId,
                       @Param("name") String name, @Param("parentId") Long parentId, @Param("now") LocalDateTime now);

    @Select("""
            SELECT EXISTS (
                SELECT 1 FROM category c JOIN ledger_entry e ON e.ledger_id = c.ledger_id AND e.category_id = c.id
                WHERE c.ledger_id = #{ledgerId} AND c.deleted_at IS NULL AND e.deleted_at IS NULL
                  AND (c.id = #{categoryId} OR c.parent_category_id = #{categoryId})
            )
            """)
    boolean hasActiveEntries(@Param("ledgerId") long ledgerId, @Param("categoryId") long categoryId);

    @Update("""
            UPDATE category SET deleted_at = #{now}, updated_at = #{now}
            WHERE ledger_id = #{ledgerId} AND deleted_at IS NULL
              AND (id = #{categoryId} OR parent_category_id = #{categoryId})
            """)
    void markDeleted(@Param("ledgerId") long ledgerId, @Param("categoryId") long categoryId,
                     @Param("now") LocalDateTime now);

    record CategoryRow(long id, Long parentCategoryId, int entryType, String name) {
    }
}
