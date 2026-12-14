package com.ledgerlite.modules.entry;

import com.fasterxml.jackson.databind.JsonNode;
import com.ledgerlite.common.api.ApiException;
import com.ledgerlite.common.api.ApiIds;
import com.ledgerlite.common.api.ApiResponse.FieldError;
import org.springframework.util.MultiValueMap;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

final class EntryInput {
    static final ZoneOffset BEIJING = ZoneOffset.ofHours(8);
    private static final Set<String> FILTER_FIELDS = Set.of("keyword", "startDate", "endDate", "entryType", "categoryId");
    private static final Set<String> WRITE_FIELDS = Set.of("amount", "categoryId", "occurredAt", "remark");
    private static final Pattern AMOUNT = Pattern.compile("[0-9]+(?:\\.[0-9]{1,2})?");
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("99999999999999999.99");
    private static final Pattern DATE = Pattern.compile("[0-9]{4}-[0-9]{2}-[0-9]{2}");
    private static final Pattern TIME = Pattern.compile(DATE.pattern() + "T[0-9]{2}:[0-9]{2}:[0-9]{2}\\+08:00");
    private static final Pattern GRAPHEME = Pattern.compile("\\X");
    private static final Pattern EDGE_SPACE = Pattern.compile("(?U)^[\\p{Zs}\\t]+|[\\p{Zs}\\t]+$");

    private EntryInput() {
    }

    record Filter(String keyword, Long start, Long end, Integer entryType, Long categoryId) {
    }

    record Listing(Filter filter, int page) {
    }

    record Changes(Integer entryType, Long categoryId, BigDecimal amount, Long occurredAt, String remark,
                   boolean hasRemark) {
    }

    static Listing listing(MultiValueMap<String, String> query) {
        Map<String, String> values = queryValues(query, true);
        String page = values.remove("page");
        int pageNumber = 1;
        if (page != null) {
            long parsed = ApiIds.parse(page, "page", "页码须为正整数");
            if (parsed > Integer.MAX_VALUE) throw invalid("page", "页码超出范围");
            pageNumber = (int) parsed;
        }
        return new Listing(filter(values), pageNumber);
    }

    static Filter exportFilters(MultiValueMap<String, String> query) {
        return filter(queryValues(query, false));
    }

    private static Map<String, String> queryValues(MultiValueMap<String, String> query, boolean allowPage) {
        Map<String, String> values = new HashMap<>();
        query.forEach((key, found) -> {
            if ((!FILTER_FIELDS.contains(key) && !(allowPage && "page".equals(key))) || found.size() != 1) {
                throw invalid(key, "查询参数有误");
            }
            values.put(key, found.get(0));
        });
        return values;
    }

    static Filter selection(JsonNode body) {
        requireObject(body, FILTER_FIELDS, false);
        Map<String, String> values = new HashMap<>();
        body.properties().forEach(field -> {
            String key = field.getKey();
            values.put(key, "entryType".equals(key) ? Integer.toString(jsonType(field.getValue()))
                    : text(field.getValue(), key));
        });
        return filter(values);
    }

    private static Filter filter(Map<String, String> values) {
        String keyword = values.get("keyword");
        if (keyword != null) {
            validText(keyword, "keyword", "备注关键词最多 100 个字符");
            if (keyword.isEmpty()) keyword = null;
        }
        LocalDate start = date(values.get("startDate"), "startDate");
        LocalDate end = date(values.get("endDate"), "endDate");
        if ((start == null) != (end == null) || start != null && start.isAfter(end)) {
            throw invalid("endDate", "请填写完整日期区间，结束日期不得早于开始日期");
        }
        String type = values.get("entryType");
        String category = values.get("categoryId");
        return new Filter(keyword, start == null ? null : start.atStartOfDay().toEpochSecond(BEIJING),
                end == null ? null : end.plusDays(1).atStartOfDay().toEpochSecond(BEIJING),
                type == null ? null : entryType(type), category == null ? null : categoryId(category));
    }

    static Changes changes(JsonNode body, boolean create) {
        requireObject(body, WRITE_FIELDS, create);
        if (!create && body.isEmpty()) throw ApiException.validationFailed(List.of());
        JsonNode type = body.get("entryType");
        JsonNode category = body.get("categoryId");
        JsonNode amount = body.get("amount");
        JsonNode time = body.get("occurredAt");
        JsonNode remark = body.get("remark");
        Integer entryType = type == null ? null : jsonType(type);
        if (create && entryType == null) entryType = 0;
        return new Changes(entryType,
                category != null || create ? categoryId(text(category, "categoryId")) : null,
                amount != null || create ? amount(text(amount, "amount")) : null,
                time == null ? null : time(text(time, "occurredAt")),
                remark == null || remark.isNull() ? null : remark(text(remark, "remark")), body.has("remark"));
    }

    static List<Long> deletionIds(JsonNode body) {
        requireObject(body, Set.of("entryIds"), false);
        JsonNode ids = body.path("entryIds");
        if (!ids.isArray() || ids.isEmpty()) throw invalid("entryIds", "请选择要删除的流水");
        Set<Long> unique = new LinkedHashSet<>();
        for (int index = 0; index < ids.size(); index++) {
            String field = "entryIds[" + index + "]";
            unique.add(ApiIds.parse(text(ids.get(index), field), field, "流水 ID 格式错误"));
        }
        return List.copyOf(unique);
    }

    static int entryType(String value) {
        if ("0".equals(value)) return 0;
        if ("1".equals(value)) return 1;
        throw invalid("entryType", "请选择收入或支出");
    }

    private static int jsonType(JsonNode value) {
        if (!value.isIntegralNumber()) throw invalid("entryType", "收支类型必须为整数 0 或 1");
        return entryType(value.asText());
    }

    private static long categoryId(String value) {
        return ApiIds.parse(value, "categoryId", "分类 ID 格式错误");
    }

    private static BigDecimal amount(String value) {
        if (AMOUNT.matcher(value).matches()) {
            BigDecimal parsed = new BigDecimal(value);
            if (parsed.signum() > 0 && parsed.compareTo(MAX_AMOUNT) <= 0) return parsed.setScale(2);
        }
        throw invalid("amount", "请输入大于 0 的金额，最多 17 位整数和 2 位小数");
    }

    private static LocalDate date(String value, String field) {
        if (value == null) return null;
        if (DATE.matcher(value).matches()) {
            try {
                LocalDate parsed = LocalDate.parse(value);
                if (parsed.getYear() >= 1) return parsed;
            } catch (DateTimeException ignored) {
                // 格式正确也可能不是有效日期。
            }
        }
        throw invalid(field, "请输入有效的日期");
    }

    private static long time(String value) {
        if (TIME.matcher(value).matches()) {
            try {
                OffsetDateTime parsed = OffsetDateTime.parse(value);
                long seconds = parsed.toEpochSecond();
                if (parsed.getYear() >= 1 && seconds <= Instant.now().getEpochSecond()) return seconds;
            } catch (DateTimeException ignored) {
                // 统一返回发生时间字段错误。
            }
        }
        throw invalid("occurredAt", "请输入有效的北京时间，精确到秒且不得晚于当前时间");
    }

    private static String remark(String value) {
        String trimmed = EDGE_SPACE.matcher(value).replaceAll("");
        return trimmed.isEmpty() ? null : validText(trimmed, "remark", "备注最多 100 个字符");
    }

    private static String validText(String value, String field, String message) {
        if (!StandardCharsets.UTF_8.newEncoder().canEncode(value)) throw invalid(field, "包含无效字符");
        if (GRAPHEME.matcher(value).results().limit(101).count() > 100
                || value.getBytes(StandardCharsets.UTF_8).length > 65535) throw invalid(field, message);
        return value;
    }

    private static String text(JsonNode value, String field) {
        if (value == null) throw invalid(field, "此项为必填项");
        if (!value.isTextual()) throw invalid(field, "此项必须是字符串");
        return value.textValue();
    }

    private static void requireObject(JsonNode body, Set<String> fields, boolean allowEntryType) {
        if (body == null || !body.isObject()) throw ApiException.validationFailed(List.of());
        body.properties().forEach(field -> {
            String name = field.getKey();
            if (!fields.contains(name) && !(allowEntryType && "entryType".equals(name))) {
                throw invalid(name, "请求不支持此字段");
            }
        });
    }

    static ApiException invalid(String field, String message) {
        return ApiException.validationFailed(List.of(new FieldError(field, "INVALID_FORMAT", message)));
    }
}
