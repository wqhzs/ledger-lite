package com.ledgerlite.modules.ledger;

import com.fasterxml.jackson.databind.JsonNode;
import com.ledgerlite.common.api.ApiException;
import com.ledgerlite.common.api.ApiIds;
import com.ledgerlite.common.api.ApiResponse;
import com.ledgerlite.common.api.ApiResponse.FieldError;
import com.ledgerlite.modules.account.AccountPrincipal;
import com.ledgerlite.modules.ledger.CategoryService.CategoryView;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/ledgers/{ledgerId}/categories")
public class CategoryController {
    private static final Pattern NAME = Pattern.compile("[\\p{IsHan}A-Za-z0-9]{1,12}");
    private static final Set<String> CREATE_FIELDS = Set.of("name", "entryType", "parentCategoryId");
    private static final Set<String> UPDATE_FIELDS = Set.of("name", "parentCategoryId");

    private final CategoryService service;

    CategoryController(CategoryService service) {
        this.service = service;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<CategoryView> create(@AuthenticationPrincipal AccountPrincipal account,
            @PathVariable String ledgerId, @RequestBody JsonNode body) {
        requireFields(body, CREATE_FIELDS);
        String name = readName(body);
        JsonNode type = body.path("entryType");
        if (!type.isIntegralNumber() || !type.canConvertToInt() || type.intValue() < 0 || type.intValue() > 1) {
            throw invalid("entryType", "请选择支出或收入");
        }
        JsonNode parent = body.path("parentCategoryId");
        Long parentId = parent.isMissingNode() || parent.isNull() ? null
                : ApiIds.parse(parent.textValue(), "parentCategoryId", "一级分类 ID 格式错误");
        return ApiResponse.success(service.create(account, ledgerId(ledgerId), name, type.intValue(), parentId));
    }

    @PatchMapping(path = "/{categoryId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ApiResponse<CategoryView> update(@AuthenticationPrincipal AccountPrincipal account,
            @PathVariable String ledgerId, @PathVariable String categoryId, @RequestBody JsonNode body) {
        requireFields(body, UPDATE_FIELDS);
        if (body.isEmpty()) throw ApiException.validationFailed(List.of());
        String name = body.has("name") ? readName(body) : null;
        Long parentId = body.has("parentCategoryId")
                ? ApiIds.parse(body.path("parentCategoryId").textValue(), "parentCategoryId", "一级分类 ID 格式错误")
                : null;
        return ApiResponse.success(service.update(account, ledgerId(ledgerId), categoryId(categoryId), name, parentId));
    }

    @DeleteMapping("/{categoryId}")
    public ApiResponse<Void> delete(@AuthenticationPrincipal AccountPrincipal account,
            @PathVariable String ledgerId, @PathVariable String categoryId) {
        service.delete(account, ledgerId(ledgerId), categoryId(categoryId));
        return ApiResponse.success(null);
    }

    private static void requireFields(JsonNode body, Set<String> fields) {
        if (!body.isObject()) throw ApiException.validationFailed(List.of());
        var names = body.fieldNames();
        while (names.hasNext()) {
            if (!fields.contains(names.next())) throw ApiException.validationFailed(List.of());
        }
    }

    private static String readName(JsonNode body) {
        JsonNode name = body.path("name");
        if (name.isMissingNode() || name.isNull() || (name.isTextual() && name.textValue().isEmpty())) {
            throw ApiException.validationFailed(List.of(new FieldError("name", "REQUIRED", "请输入分类名称")));
        }
        if (!name.isTextual() || !NAME.matcher(name.textValue()).matches()) {
            throw invalid("name", "使用 1–12 个中文、英文字母或数字");
        }
        return name.textValue();
    }

    private static ApiException invalid(String field, String message) {
        return ApiException.validationFailed(List.of(new FieldError(field, "INVALID_FORMAT", message)));
    }

    private static long ledgerId(String value) {
        return ApiIds.parse(value, "ledgerId", "账本 ID 格式错误");
    }

    private static long categoryId(String value) {
        return ApiIds.parse(value, "categoryId", "分类 ID 格式错误");
    }
}
