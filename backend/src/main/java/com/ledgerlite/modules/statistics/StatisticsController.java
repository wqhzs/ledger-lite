package com.ledgerlite.modules.statistics;

import com.ledgerlite.common.api.ApiException;
import com.ledgerlite.common.api.ApiIds;
import com.ledgerlite.common.api.ApiResponse;
import com.ledgerlite.common.api.ApiResponse.FieldError;
import com.ledgerlite.modules.account.AccountPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;
import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/api/ledgers/{ledgerId}/statistics")
public class StatisticsController {
    private final StatisticsService statistics;

    StatisticsController(StatisticsService statistics) {
        this.statistics = statistics;
    }

    @GetMapping("/monthly-summary")
    public ApiResponse<StatisticsService.MonthlySummary> monthlySummary(
            @AuthenticationPrincipal AccountPrincipal account, @PathVariable String ledgerId,
            @RequestParam MultiValueMap<String, String> query) {
        validateQuery(query, Set.of("month"));
        return ApiResponse.success(statistics.monthlySummary(account, ledgerId(ledgerId), month(query)));
    }

    @GetMapping("/lifetime-summary")
    public ApiResponse<StatisticsService.LifetimeSummary> lifetimeSummary(
            @AuthenticationPrincipal AccountPrincipal account, @PathVariable String ledgerId,
            @RequestParam MultiValueMap<String, String> query) {
        validateQuery(query, Set.of());
        return ApiResponse.success(statistics.lifetimeSummary(account, ledgerId(ledgerId)));
    }

    @GetMapping("/category-breakdown")
    public ApiResponse<StatisticsService.CategoryBreakdown> categoryBreakdown(
            @AuthenticationPrincipal AccountPrincipal account, @PathVariable String ledgerId,
            @RequestParam MultiValueMap<String, String> query) {
        validateQuery(query, Set.of("month", "entryType"));
        String entryType = query.getFirst("entryType");
        if (!"0".equals(entryType) && !"1".equals(entryType)) {
            throw invalid("entryType", "请选择收入或支出");
        }
        return ApiResponse.success(statistics.categoryBreakdown(
                account, ledgerId(ledgerId), month(query), Integer.parseInt(entryType)));
    }

    @GetMapping("/monthly-trend")
    public ApiResponse<StatisticsService.MonthlyTrend> monthlyTrend(
            @AuthenticationPrincipal AccountPrincipal account, @PathVariable String ledgerId,
            @RequestParam MultiValueMap<String, String> query) {
        validateQuery(query, Set.of("year"));
        int currentYear = YearMonth.now(StatisticsService.BEIJING).getYear();
        String value = query.getFirst("year");
        if (value == null) return ApiResponse.success(statistics.monthlyTrend(account, ledgerId(ledgerId), currentYear));
        if (!value.matches("(?!0000)[0-9]{4}") || Integer.parseInt(value) > currentYear) {
            throw invalid("year", "请选择有效且不晚于当前的年份");
        }
        return ApiResponse.success(statistics.monthlyTrend(account, ledgerId(ledgerId), Integer.parseInt(value)));
    }

    private static YearMonth month(MultiValueMap<String, String> query) {
        YearMonth currentMonth = YearMonth.now(StatisticsService.BEIJING);
        String value = query.getFirst("month");
        if (value == null) return currentMonth;
        if (!value.matches("(?!0000)[0-9]{4}-(0[1-9]|1[0-2])") || YearMonth.parse(value).isAfter(currentMonth)) {
            throw invalid("month", "请选择有效且不晚于当前的月份");
        }
        return YearMonth.parse(value);
    }

    private static void validateQuery(MultiValueMap<String, String> query, Set<String> allowedFields) {
        query.forEach((key, values) -> {
            if (!allowedFields.contains(key) || values.size() != 1) throw invalid(key, "查询参数有误");
        });
    }

    private static ApiException invalid(String field, String message) {
        return ApiException.validationFailed(List.of(new FieldError(field, "INVALID_FORMAT", message)));
    }

    private static long ledgerId(String value) {
        return ApiIds.parse(value, "ledgerId", "账本 ID 格式错误");
    }
}
