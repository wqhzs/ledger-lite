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
    private static final Pattern LETTER = Pattern.compile("[A-Za-z]");
    private static final Pattern DIGIT = Pattern.compile("[0-9]");

    static Registration parse(JsonNode body) {
        // 只接受接口约定的字段，避免客户端传入内部账号属性。
        AccountCredentials.requireAllowedFields(body, FIELDS);

        List<FieldError> errors = new ArrayList<>();
        String accountName = AccountCredentials.readAccountName(body, errors);
        String password = AccountCredentials.requiredString(body, "password", errors);
        if (password != null && AccountCredentials.validatePasswordLength(password, errors)
                && (!LETTER.matcher(password).find() || !DIGIT.matcher(password).find()
                || !AccountCredentials.hasValidUnicode(password))) {
            errors.add(new FieldError("password", "INVALID_FORMAT", "密码须包含英文字母和数字，并使用有效字符"));
        }
        String confirmation = AccountCredentials.requiredString(body, "passwordConfirmation", errors);
        if (password != null && confirmation != null && !password.equals(confirmation)) {
            errors.add(new FieldError("passwordConfirmation", "MISMATCH", "两次输入的密码不一致"));
        }
        if (!errors.isEmpty()) {
            throw ApiException.validationFailed(errors);
        }
        return new Registration(accountName, password);
    }
}
