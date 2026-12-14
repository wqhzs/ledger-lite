package com.ledgerlite.modules.entry;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import org.apache.ibatis.cursor.Cursor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Mapper
interface EntryMapper extends BaseMapper<LedgerEntry> {
    // 列表、汇总和全选使用相同筛选；LOCATE 按字面匹配备注里的 %、_ 等字符。
    String FILTER = """
            FROM ledger_entry e
            JOIN category c ON c.id = e.category_id AND c.ledger_id = e.ledger_id
            WHERE e.ledger_id = #{ledgerId} AND e.deleted_at IS NULL
            <if test="filter.start != null">
              AND e.occurred_at_epoch_second &gt;= #{filter.start} AND e.occurred_at_epoch_second &lt; #{filter.end}
            </if>
            <if test="filter.entryType != null">AND e.entry_type = #{filter.entryType}</if>
            <if test="filter.categoryId != null">
              AND c.deleted_at IS NULL
              <choose>
                <when test="parentCategory">AND c.parent_category_id = #{filter.categoryId}</when>
                <otherwise>AND e.category_id = #{filter.categoryId}</otherwise>
              </choose>
            </if>
            <if test="filter.keyword != null">AND LOCATE(LOWER(#{filter.keyword}), LOWER(e.remark)) &gt; 0</if>
            """;
    String COLUMNS = """
            e.id, e.entry_type AS entryType, e.amount, e.category_id AS categoryId, c.name AS categoryName,
            e.occurred_at_epoch_second AS occurredAt, e.remark
            """;
    String ORDER = " ORDER BY e.occurred_at_epoch_second DESC, e.id DESC ";
    String IDS = "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>";

    @Select("<script> SELECT " + COLUMNS + FILTER + ORDER + "LIMIT #{limit} OFFSET #{offset} </script>")
    List<EntryRow> list(@Param("ledgerId") long ledgerId, @Param("filter") EntryInput.Filter filter,
                        @Param("parentCategory") boolean parentCategory, @Param("limit") int limit,
                        @Param("offset") long offset);

    // 用上一批最后一行定位下一批，发生时间相同时继续按 ID 排序。
    @Select("<script> SELECT " + COLUMNS + FILTER + """
            <if test="after != null">
              AND (e.occurred_at_epoch_second &lt; #{after.occurredAt}
                OR (e.occurred_at_epoch_second = #{after.occurredAt} AND e.id &lt; #{after.id}))
            </if>
            """ + ORDER + "LIMIT #{limit} </script>")
    Cursor<EntryRow> exportBatch(@Param("ledgerId") long ledgerId, @Param("filter") EntryInput.Filter filter,
                                 @Param("parentCategory") boolean parentCategory, @Param("after") EntryRow after,
                                 @Param("limit") int limit);

    @Select("""
            <script> SELECT COUNT(*) AS total,
              COALESCE(SUM(CASE WHEN e.entry_type = 1 THEN CAST(e.amount AS DECIMAL(40,2)) ELSE 0 END), 0) AS income,
              COALESCE(SUM(CASE WHEN e.entry_type = 0 THEN CAST(e.amount AS DECIMAL(40,2)) ELSE 0 END), 0) AS expense
            """ + FILTER + "</script>")
    Totals totals(@Param("ledgerId") long ledgerId, @Param("filter") EntryInput.Filter filter,
                  @Param("parentCategory") boolean parentCategory);

    @Select("<script> SELECT e.id " + FILTER + ORDER + "</script>")
    List<Long> selectIds(@Param("ledgerId") long ledgerId, @Param("filter") EntryInput.Filter filter,
                         @Param("parentCategory") boolean parentCategory);

    @Select("SELECT " + COLUMNS + """
            FROM ledger_entry e JOIN category c ON c.id = e.category_id AND c.ledger_id = e.ledger_id
            WHERE e.ledger_id = #{ledgerId} AND e.id = #{entryId} AND e.deleted_at IS NULL
            """)
    EntryRow findActive(@Param("ledgerId") long ledgerId, @Param("entryId") long entryId);

    @Update("""
            UPDATE ledger_entry SET category_id = #{entry.categoryId}, amount = #{entry.amount},
              occurred_at_epoch_second = #{entry.occurredAt}, remark = #{entry.remark,jdbcType=LONGVARCHAR}, updated_at = #{now}
            WHERE ledger_id = #{ledgerId} AND id = #{entry.id} AND deleted_at IS NULL
            """)
    void updateEntry(@Param("ledgerId") long ledgerId, @Param("entry") EntryRow entry, @Param("now") LocalDateTime now);

    @Select("<script> SELECT COUNT(*) FROM ledger_entry WHERE ledger_id = #{ledgerId} AND id IN " + IDS + "</script>")
    int countOwned(@Param("ledgerId") long ledgerId, @Param("ids") List<Long> ids);

    @Update("<script> UPDATE ledger_entry SET deleted_at = #{now}, updated_at = #{now} "
            + "WHERE ledger_id = #{ledgerId} AND deleted_at IS NULL AND id IN " + IDS + "</script>")
    int softDelete(@Param("ledgerId") long ledgerId, @Param("ids") List<Long> ids, @Param("now") LocalDateTime now);

    @Select("""
            SELECT c.id, c.parent_category_id AS parentId, c.entry_type AS entryType, c.name
            FROM category c LEFT JOIN category p ON p.id = c.parent_category_id AND p.ledger_id = c.ledger_id
            WHERE c.ledger_id = #{ledgerId} AND c.id = #{id} AND c.deleted_at IS NULL
              AND (c.parent_category_id IS NULL OR (p.id IS NOT NULL AND p.deleted_at IS NULL
                  AND p.parent_category_id IS NULL AND p.entry_type = c.entry_type))
            """)
    CategoryRef findCategory(@Param("ledgerId") long ledgerId, @Param("id") long id);

    @Select("""
            SELECT c.id, c.parent_category_id AS parentId, c.entry_type AS entryType, c.name,
              COALESCE(t.amount, 0) AS amount
            FROM category c
            LEFT JOIN (
              SELECT category_id, SUM(CAST(amount AS DECIMAL(40,2))) AS amount
              FROM ledger_entry WHERE ledger_id = #{ledgerId} AND entry_type = #{type} AND deleted_at IS NULL
              GROUP BY category_id
            ) t ON t.category_id = c.id
            WHERE c.ledger_id = #{ledgerId} AND c.entry_type = #{type} AND c.deleted_at IS NULL
            ORDER BY c.created_at DESC, c.id DESC
            """)
    List<CategoryRow> categories(@Param("ledgerId") long ledgerId, @Param("type") int type);

    record EntryRow(long id, int entryType, BigDecimal amount, long categoryId, String categoryName,
                    long occurredAt, String remark) {
    }

    record Totals(long total, BigDecimal income, BigDecimal expense) {
    }

    record CategoryRef(long id, Long parentId, int entryType, String name) {
    }

    record CategoryRow(long id, Long parentId, int entryType, String name, BigDecimal amount) {
    }
}
