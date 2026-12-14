package com.ledgerlite.modules.account;

import com.fasterxml.jackson.databind.JsonNode;
import com.ledgerlite.common.api.ApiException;
import com.ledgerlite.common.api.ApiResponse.FieldError;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

record PasswordChange(String currentPassword, String newPassword) {
    private static final Set<String> FIELDS = Set.of("currentPassword", "newPassword", "newPasswordConfirmation");

    static PasswordChange parse(JsonNode body) {
        AccountCredentials.requireAllowedFields(body, FIELDS);
        List<FieldError> errors = new ArrayList<>();
        String current = AccountCredentials.readExistingPassword(body, "currentPassword", errors);
        String next = AccountCredentials.readNewPassword(body, "newPassword", "newPasswordConfirmation", errors);
        if (!errors.isEmpty()) {
            throw ApiException.validationFailed(errors);
        }
        return new PasswordChange(current, next);
    }
}
