package com.ledgerlite.modules.account;

import com.fasterxml.jackson.databind.JsonNode;
import com.ledgerlite.common.api.ApiException;
import com.ledgerlite.common.api.ApiResponse.FieldError;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

record AccountCredentials(String accountName, String password) {
    private static final Set<String> LOGIN_FIELDS = Set.of("accountName", "password");
    private static final Set<String> CANCELLATION_FIELDS = Set.of("currentPassword");
    private static final Pattern ACCOUNT_NAME = Pattern.compile("[A-Za-z0-9_]{4,20}");
    private static final Pattern LETTER = Pattern.compile("[A-Za-z]");
    private static final Pattern DIGIT = Pattern.compile("[0-9]");

    static AccountCredentials parseLogin(JsonNode body) {
        requireAllowedFields(body, LOGIN_FIELDS);
        List<FieldError> errors = new ArrayList<>();
        String accountName = readAccountName(body, errors);
        String password = readExistingPassword(body, "password", errors);
        if (!errors.isEmpty()) {
            throw ApiException.validationFailed(errors);
        }
        return new AccountCredentials(accountName, password);
    }

    static void requireAllowedFields(JsonNode body, Set<String> fields) {
        if (body == null || !body.isObject()) {
            throw ApiException.validationFailed(List.of());
        }
        var names = body.fieldNames();
        while (names.hasNext()) {
            if (!fields.contains(names.next())) {
                throw ApiException.validationFailed(List.of());
            }
        }
    }

    static String readAccountName(JsonNode body, List<FieldError> errors) {
        String accountName = requiredString(body, "accountName", errors);
        if (accountName != null && !ACCOUNT_NAME.matcher(accountName).matches()) {
            errors.add(new FieldError("accountName", "INVALID_FORMAT", "请输入 4–20 位英文字母、数字或下划线"));
        }
        return accountName;
    }

    static String parseCancellation(JsonNode body) {
        requireAllowedFields(body, CANCELLATION_FIELDS);
        List<FieldError> errors = new ArrayList<>();
        String password = readExistingPassword(body, "currentPassword", errors);
        if (!errors.isEmpty()) {
            throw ApiException.validationFailed(errors);
        }
        return password;
    }

    static String readExistingPassword(JsonNode body, String field, List<FieldError> errors) {
        String password = requiredString(body, field, errors);
        if (password != null && validatePasswordLength(password, field, errors) && !hasValidUnicode(password)) {
            errors.add(new FieldError(field, "INVALID_FORMAT", "密码包含无效字符"));
        }
        return password;
    }

    static String readNewPassword(JsonNode body, String field, String confirmationField, List<FieldError> errors) {
        String password = requiredString(body, field, errors);
        if (password != null && validatePasswordLength(password, field, errors)
                && (!LETTER.matcher(password).find() || !DIGIT.matcher(password).find() || !hasValidUnicode(password))) {
            errors.add(new FieldError(field, "INVALID_FORMAT", "密码须包含英文字母和数字，并使用有效字符"));
        }
        String confirmation = requiredString(body, confirmationField, errors);
        if (password != null && confirmation != null && !password.equals(confirmation)) {
            errors.add(new FieldError(confirmationField, "MISMATCH", "两次输入的密码不一致"));
        }
        return password;
    }

    private static boolean validatePasswordLength(String password, String field, List<FieldError> errors) {
        // 按 Unicode 码点计数，例如一个表情按一个字符计算。
        int length = password.codePointCount(0, password.length());
        if (length < 8 || length > 20) {
            errors.add(new FieldError(field, "OUT_OF_RANGE", "请输入 8–20 个字符"));
            return false;
        }
        return true;
    }

    private static boolean hasValidUnicode(String password) {
        return password.codePoints().noneMatch(value -> value >= Character.MIN_SURROGATE
                && value <= Character.MAX_SURROGATE);
    }

    // 严格要求字符串类型，保留密码原值供确认和哈希使用。
    static String requiredString(JsonNode body, String field, List<FieldError> errors) {
        JsonNode value = body.get(field);
        if (value == null || value.isNull() || (value.isTextual() && value.textValue().isEmpty())) {
            errors.add(new FieldError(field, "REQUIRED", "此项为必填项"));
        } else if (!value.isTextual()) {
            errors.add(new FieldError(field, "INVALID_FORMAT", "此项必须是字符串"));
        } else {
            return value.textValue();
        }
        return null;
    }
}
