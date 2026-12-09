package com.ledgerlite.common.api;

import java.util.List;
import java.util.regex.Pattern;

public final class ApiIds {
    private static final Pattern ID = Pattern.compile("[1-9][0-9]{0,18}");

    private ApiIds() {
    }

    public static long parse(String value, String field, String message) {
        if (value != null && ID.matcher(value).matches()) {
            try {
                return Long.parseLong(value);
            } catch (NumberFormatException ignored) {
                // 19 位十进制字符串仍可能超出 BIGINT 的范围。
            }
        }
        throw ApiException.validationFailed(List.of(new ApiResponse.FieldError(field, "INVALID_FORMAT", message)));
    }
}
