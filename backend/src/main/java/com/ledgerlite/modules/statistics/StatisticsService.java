package com.ledgerlite.modules.statistics;

import com.ledgerlite.modules.account.AccountPrincipal;
import com.ledgerlite.modules.ledger.LedgerService;
import com.ledgerlite.modules.statistics.StatisticsMapper.MonthPeriod;
import com.ledgerlite.modules.statistics.StatisticsMapper.Totals;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.IntStream;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class StatisticsService {
    static final ZoneOffset BEIJING = ZoneOffset.ofHours(8);
    private final LedgerService ledgers;
    private final StatisticsMapper statistics;

    StatisticsService(LedgerService ledgers, StatisticsMapper statistics) {
        this.ledgers = ledgers;
        this.statistics = statistics;
    }

    public MonthlySummary monthlySummary(AccountPrincipal account, long ledgerId, YearMonth month) {
        ledgers.requireActiveLedger(account, ledgerId);
        return new MonthlySummary(month.toString(), summary(statistics.totals(ledgerId, period(month))));
    }

    public LifetimeSummary lifetimeSummary(AccountPrincipal account, long ledgerId) {
        ledgers.requireActiveLedger(account, ledgerId);
        return new LifetimeSummary(summary(statistics.totals(ledgerId, null)));
    }

    public CategoryBreakdown categoryBreakdown(AccountPrincipal account, long ledgerId, YearMonth month, int type) {
        ledgers.requireActiveLedger(account, ledgerId);
        var totals = statistics.categoryTotals(ledgerId, type, period(month));
        BigDecimal total = totals.stream().map(StatisticsMapper.CategoryTotal::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        var items = totals.stream().map(row -> new CategoryShare(
                Long.toString(row.categoryId()), row.categoryName(), money(row.amount()),
                row.amount().divide(total, 8, RoundingMode.HALF_UP).toPlainString())).toList();
        return new CategoryBreakdown(month.toString(), type, money(total), items);
    }

    public MonthlyTrend monthlyTrend(AccountPrincipal account, long ledgerId, int year) {
        ledgers.requireActiveLedger(account, ledgerId);
        var periods = IntStream.rangeClosed(1, 12).mapToObj(month -> period(YearMonth.of(year, month))).toList();
        var items = statistics.monthlyTotals(ledgerId, periods).stream()
                .map(row -> new TrendMonth(row.month(), money(row.income()), money(row.expense()))).toList();
        return new MonthlyTrend(periods.get(0).month().substring(0, 4), items);
    }

    private static MonthPeriod period(YearMonth month) {
        return new MonthPeriod(month.toString(), month.atDay(1).atStartOfDay().toEpochSecond(BEIJING),
                month.plusMonths(1).atDay(1).atStartOfDay().toEpochSecond(BEIJING));
    }

    private static Summary summary(Totals totals) {
        return new Summary(money(totals.income()), money(totals.expense()),
                money(totals.income().subtract(totals.expense())));
    }

    private static String money(BigDecimal amount) {
        return amount.setScale(2).toPlainString();
    }

    public record Summary(String income, String expense, String balance) {}
    public record MonthlySummary(String month, Summary summary) {}
    public record LifetimeSummary(Summary summary) {}
    public record CategoryShare(String categoryId, String categoryName, String amount, String ratio) {}
    public record CategoryBreakdown(String month, int entryType, String totalAmount, List<CategoryShare> items) {}
    public record TrendMonth(String month, String income, String expense) {}
    public record MonthlyTrend(String year, List<TrendMonth> items) {}
}
