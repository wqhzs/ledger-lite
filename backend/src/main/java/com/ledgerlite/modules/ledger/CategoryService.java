package com.ledgerlite.modules.ledger;

import com.ledgerlite.common.api.ApiException;
import com.ledgerlite.common.api.ApiResponse.FieldError;
import com.ledgerlite.modules.account.AccountPrincipal;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;

@Service
public class CategoryService {
    private final LedgerService ledgers;
    private final LedgerCategoryMapper categories;

    CategoryService(LedgerService ledgers, LedgerCategoryMapper categories) {
        this.ledgers = ledgers;
        this.categories = categories;
    }

    @Transactional
    public CategoryView create(AccountPrincipal account, long ledgerId, String name, int entryType, Long parentId) {
        ledgers.lockActiveLedgerForWrite(account, ledgerId);
        if (parentId != null) {
            requireParent(ledgerId, parentId, entryType);
        }
        var category = new LedgerCategory(ledgerId, parentId, entryType, name, LocalDateTime.now(ZoneOffset.UTC));
        try {
            categories.insert(category);
        } catch (DuplicateKeyException exception) {
            throw nameTaken();
        }
        return view(category.getId(), parentId, entryType, name);
    }

    @Transactional
    public CategoryView update(AccountPrincipal account, long ledgerId, long categoryId, String name, Long parentId) {
        // 校验和更新共用账本锁，避免目标一级分类在移动期间被删除。
        ledgers.lockActiveLedgerForWrite(account, ledgerId);
        var category = requireActive(ledgerId, categoryId);
        if (parentId != null) {
            if (category.parentCategoryId() == null) {
                throw ApiException.validationFailed(List.of(new FieldError(
                        "parentCategoryId", "INVALID_REFERENCE", "只有二级分类可以更换所属一级分类")));
            }
            requireParent(ledgerId, parentId, category.entryType());
        }
        String updatedName = name == null ? category.name() : name;
        Long updatedParentId = parentId == null ? category.parentCategoryId() : parentId;
        if (!category.name().equals(updatedName) || !Objects.equals(category.parentCategoryId(), updatedParentId)) {
            try {
                categories.updateDetails(ledgerId, categoryId, updatedName, updatedParentId, LocalDateTime.now(ZoneOffset.UTC));
            } catch (DuplicateKeyException exception) {
                throw nameTaken();
            }
        }
        return view(categoryId, updatedParentId, category.entryType(), updatedName);
    }

    @Transactional
    public void delete(AccountPrincipal account, long ledgerId, long categoryId) {
        // 与流水写入共用账本锁，避免检查引用后又写入指向该分类的流水。
        ledgers.lockActiveLedgerForWrite(account, ledgerId);
        requireActive(ledgerId, categoryId);
        if (categories.hasActiveEntries(ledgerId, categoryId)) {
            throw new ApiException(HttpStatus.CONFLICT, "CATEGORY_IN_USE", "分类仍有正常流水引用", List.of());
        }
        categories.markDeleted(ledgerId, categoryId, LocalDateTime.now(ZoneOffset.UTC));
    }

    private LedgerCategoryMapper.CategoryRow requireActive(long ledgerId, long categoryId) {
        var category = categories.findActive(ledgerId, categoryId);
        if (category == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "资源不存在", List.of());
        }
        return category;
    }

    private void requireParent(long ledgerId, long parentId, int entryType) {
        var parent = categories.findActive(ledgerId, parentId);
        if (parent == null || parent.parentCategoryId() != null || parent.entryType() != entryType) {
            throw ApiException.validationFailed(List.of(new FieldError(
                    "parentCategoryId", "INVALID_REFERENCE", "请选择当前收支类型下可用的一级分类")));
        }
    }

    private static ApiException nameTaken() {
        return new ApiException(HttpStatus.CONFLICT, "CATEGORY_NAME_TAKEN", "分类名称已存在", List.of());
    }

    private static CategoryView view(long id, Long parentId, int entryType, String name) {
        return new CategoryView(Long.toString(id), parentId == null ? null : parentId.toString(), entryType, name);
    }

    public record CategoryView(String id, String parentCategoryId, int entryType, String name) {
    }
}
