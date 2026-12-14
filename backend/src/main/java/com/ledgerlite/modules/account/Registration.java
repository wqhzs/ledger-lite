package com.ledgerlite.modules.account;

import com.fasterxml.jackson.databind.JsonNode;
import com.ledgerlite.common.api.ApiException;
import com.ledgerlite.common.api.ApiResponse.FieldError;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

record Registration(String accountName, String password) {
    private static final Set<String> FIELDS = Set.of("accountName", "password", "passwordConfirmation");

    static Registration parse(JsonNode body) {
        // 只接受接口约定的字段，避免客户端传入内部账号属性。
        AccountCredentials.requireAllowedFields(body, FIELDS);

        List<FieldError> errors = new ArrayList<>();
        String accountName = AccountCredentials.readAccountName(body, errors);
        String password = AccountCredentials.readNewPassword(body, "password", "passwordConfirmation", errors);
        if (!errors.isEmpty()) {
            throw ApiException.validationFailed(errors);
        }
        return new Registration(accountName, password);
    }
}
