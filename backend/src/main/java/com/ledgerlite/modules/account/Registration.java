package com.ledgerlite.modules.account;

import com.fasterxml.jackson.databind.JsonNode;
import com.ledgerlite.common.api.ApiException;
import com.ledgerlite.common.api.ApiResponse.FieldError;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

record Registration(String accountName, String password) {
    private static final Set<String> FIELDS = Set.of("accountName", "password", "passwordConfirmation");
    private static final Pattern ACCOUNT_NAME = Pattern.compile("[A-Za-z0-9_]{4,20}");
    private static final Pattern LETTER = Pattern.compile("[A-Za-z]");
    private static final Pattern DIGIT = Pattern.compile("[0-9]");

    static Registration parse(JsonNode body) {
        if (body == null || !body.isObject()) {
            throw ApiException.validationFailed(List.of());
        }
        var names = body.fieldNames();
        while (names.hasNext()) {
            if (!FIELDS.contains(names.next())) {
                throw ApiException.validationFailed(List.of());
            }
        }

        List<FieldError> errors = new ArrayList<>();
        String accountName = requiredString(body, "accountName", errors);
        if (accountName != null && !ACCOUNT_NAME.matcher(accountName).matches()) {
            errors.add(new FieldError("accountName", "INVALID_FORMAT", "请输入 4–20 位英文字母、数字或下划线"));
        }
        String password = requiredString(body, "password", errors);
        if (password != null) {
            int length = password.codePointCount(0, password.length());
            if (length < 8 || length > 20) {
                errors.add(new FieldError("password", "OUT_OF_RANGE", "请输入 8–20 个字符"));
            } else if (!LETTER.matcher(password).find() || !DIGIT.matcher(password).find()
                    || password.codePoints().anyMatch(value -> value >= Character.MIN_SURROGATE
                    && value <= Character.MAX_SURROGATE)) {
                errors.add(new FieldError("password", "INVALID_FORMAT", "密码须包含英文字母和数字，并使用有效字符"));
            }
        }
        String confirmation = requiredString(body, "passwordConfirmation", errors);
        if (password != null && confirmation != null && !password.equals(confirmation)) {
            errors.add(new FieldError("passwordConfirmation", "MISMATCH", "两次输入的密码不一致"));
        }
        if (!errors.isEmpty()) {
            throw ApiException.validationFailed(errors);
        }
        return new Registration(accountName, password);
    }

    private static String requiredString(JsonNode body, String field, List<FieldError> errors) {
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
