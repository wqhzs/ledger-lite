package com.ledgerlite.modules.statistics;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.util.List;

@Mapper
interface StatisticsMapper {
    String TOTALS = """
            COALESCE(SUM(CASE WHEN e.entry_type = 1 THEN CAST(e.amount AS DECIMAL(40, 2)) ELSE 0 END), 0) AS income,
            COALESCE(SUM(CASE WHEN e.entry_type = 0 THEN CAST(e.amount AS DECIMAL(40, 2)) ELSE 0 END), 0) AS expense
            """;

    @Select("<script>SELECT " + TOTALS + """
            FROM ledger_entry e
            WHERE e.ledger_id = #{ledgerId} AND e.deleted_at IS NULL
            <if test="period != null">
              AND e.occurred_at_epoch_second &gt;= #{period.start} AND e.occurred_at_epoch_second &lt; #{period.end}
            </if>
            </script>
            """)
    Totals totals(@Param("ledgerId") long ledgerId, @Param("period") MonthPeriod period);

    @Select("""
            SELECT c.id AS categoryId, c.name AS categoryName, SUM(CAST(e.amount AS DECIMAL(40, 2))) AS amount
            FROM ledger_entry e
            JOIN category c ON c.id = e.category_id AND c.ledger_id = e.ledger_id
            WHERE e.ledger_id = #{ledgerId} AND e.entry_type = #{type} AND e.deleted_at IS NULL
              AND c.parent_category_id IS NOT NULL AND c.deleted_at IS NULL
              AND e.occurred_at_epoch_second >= #{period.start} AND e.occurred_at_epoch_second < #{period.end}
            GROUP BY c.id, c.name
            HAVING amount > 0
            ORDER BY amount DESC, c.id DESC
            """)
    List<CategoryTotal> categoryTotals(@Param("ledgerId") long ledgerId, @Param("type") int type,
                                       @Param("period") MonthPeriod period);

    // 以应用生成的北京时间月界分桶，兼容 1970 年以前的流水，也保留没有匹配流水的月份。
    @Select("""
            <script>
            WITH months AS (
              <foreach collection="periods" item="period" separator=" UNION ALL ">
                SELECT #{period.month} AS month, #{period.start} AS start_at, #{period.end} AS end_at
              </foreach>
            )
            SELECT m.month, """ + TOTALS + """
            FROM months m
            LEFT JOIN ledger_entry e ON e.ledger_id = #{ledgerId} AND e.deleted_at IS NULL
              AND e.occurred_at_epoch_second &gt;= m.start_at AND e.occurred_at_epoch_second &lt; m.end_at
            GROUP BY m.month ORDER BY m.month
            </script>
            """)
    List<MonthTotal> monthlyTotals(@Param("ledgerId") long ledgerId, @Param("periods") List<MonthPeriod> periods);

    record MonthPeriod(String month, long start, long end) {
    }

    record Totals(BigDecimal income, BigDecimal expense) {
    }

    record CategoryTotal(long categoryId, String categoryName, BigDecimal amount) {
    }

    record MonthTotal(String month, BigDecimal income, BigDecimal expense) {
    }
}
