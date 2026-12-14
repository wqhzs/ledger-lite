package com.ledgerlite.modules.ledger;

import com.ledgerlite.common.api.ApiException;
import com.ledgerlite.modules.account.AccountPrincipal;
import com.ledgerlite.modules.account.AccountService;
import com.ledgerlite.modules.ledger.LedgerMapper.LedgerRow;
import com.ledgerlite.modules.ledger.LedgerMapper.TrashedLedgerRow;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@Service
public class LedgerService {
    private static final int TRASH_RETENTION_DAYS = 30;
    private static final int EXPENSE = 0;
    private static final int INCOME = 1;
    private static final List<CategoryGroup> DEFAULT_CATEGORIES = List.of(
            new CategoryGroup(INCOME, "职业收入", List.of("工资", "奖金")),
            new CategoryGroup(INCOME, "其他收入", List.of("利息", "礼金")),
            new CategoryGroup(EXPENSE, "餐饮", List.of("早餐", "午餐", "晚餐")),
            new CategoryGroup(EXPENSE, "交通", List.of("公交地铁", "打车")),
            new CategoryGroup(EXPENSE, "居家", List.of("日用品", "房租")),
            new CategoryGroup(EXPENSE, "购物", List.of("服饰", "数码"))
    );

    private final AccountService accounts;
    private final LedgerMapper ledgers;
    private final LedgerCategoryMapper categories;

    LedgerService(AccountService accounts, LedgerMapper ledgers, LedgerCategoryMapper categories) {
        this.accounts = accounts;
        this.ledgers = ledgers;
        this.categories = categories;
    }

    @Transactional
    public LedgerRow createLedger(AccountPrincipal account, String name) {
        accounts.requireActiveSessionForWrite(account);
        LocalDateTime now = utcNow();
        var ledger = new Ledger(account.accountId(), name, now);
        try {
            ledgers.insert(ledger);
        } catch (DuplicateKeyException exception) {
            throw ledgerNameTaken();
        }
        initializeCategories(ledger.getId(), now);
        return new LedgerRow(ledger.getId(), name, now);
    }

    @Transactional
    public LedgerRow renameLedger(AccountPrincipal account, long ledgerId, String name) {
        LedgerRow ledger = requireActiveLedgerForWrite(account, ledgerId);
        if (ledger.name().equals(name)) {
            return ledger;
        }
        try {
            ledgers.updateName(ledgerId, name, utcNow());
        } catch (DuplicateKeyException exception) {
            throw ledgerNameTaken();
        }
        return new LedgerRow(ledger.id(), name, ledger.createdAt());
    }

    @Transactional
    public void trashLedger(AccountPrincipal account, long ledgerId) {
        requireActiveLedgerForWrite(account, ledgerId);
        // 删除时间是回收站保留期的起点，分类和流水保留各自的原有状态。
        ledgers.markDeleted(ledgerId, utcNow());
    }

    List<TrashedLedger> listTrashedLedgers(AccountPrincipal account) {
        LocalDateTime now = utcNow();
        return ledgers.findTrashedByAccount(account.accountId(), trashCutoff(now)).stream()
                .map(row -> {
                    Duration remaining = Duration.between(now, row.deletedAt().plusDays(TRASH_RETENTION_DAYS));
                    long days = remaining.toDays();
                    long remainingDays = remaining.minusDays(days).isZero() ? days : days + 1;
                    return new TrashedLedger(row.id(), row.name(), row.deletedAt(), remainingDays);
                })
                .toList();
    }

    @Transactional
    public LedgerRow restoreLedger(AccountPrincipal account, long ledgerId) {
        accounts.requireActiveSessionForWrite(account);
        TrashedLedgerRow ledger = ledgers.lockTrashedLedger(account.accountId(), ledgerId);
        LocalDateTime now = utcNow();
        requireRetained(ledger, now);
        ledgers.restore(ledgerId, now);
        return new LedgerRow(ledger.id(), ledger.name(), ledger.createdAt());
    }

    @Transactional
    public void deleteTrashedLedger(AccountPrincipal account, long ledgerId) {
        accounts.requireActiveSessionForWrite(account);
        TrashedLedgerRow ledger = ledgers.lockTrashedLedger(account.accountId(), ledgerId);
        requireRetained(ledger, utcNow());
        purgeLedger(ledgerId);
    }

    @Transactional
    public void deleteExpiredLedger(long accountId, long ledgerId) {
        if (!accounts.lockForLedgerCleanup(accountId)) return;
        TrashedLedgerRow ledger = ledgers.lockTrashedLedger(accountId, ledgerId);
        // 扫描后账本可能已恢复或再次移入回收站，持锁后重新核验。
        if (ledger != null && !ledger.deletedAt().isAfter(trashCutoff(utcNow()))) {
            purgeLedger(ledgerId);
        }
    }

    private static void requireRetained(TrashedLedgerRow ledger, LocalDateTime now) {
        if (ledger == null || !ledger.deletedAt().isAfter(trashCutoff(now))) {
            throw ledgerUnavailable();
        }
    }

    private void purgeLedger(long ledgerId) {
        // 物理删除覆盖已单独软删除的记录，三个步骤共用调用方事务。
        ledgers.deleteAllEntries(ledgerId);
        ledgers.deleteAllCategories(ledgerId);
        ledgers.deleteLedger(ledgerId);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void purgeAccountLedgers(long accountId) {
        // 调用方持有账号排他锁，按流水、分类、账本的顺序删除该账号全部账本数据。
        ledgers.deleteEntriesForAccount(accountId);
        ledgers.deleteCategoriesForAccount(accountId);
        ledgers.deleteLedgersForAccount(accountId);
    }

    public void requireActiveLedger(AccountPrincipal account, long ledgerId) {
        activeLedger(account, ledgerId);
    }

    public String activeLedgerName(AccountPrincipal account, long ledgerId) {
        return activeLedger(account, ledgerId).name();
    }

    LedgerRow activeLedger(AccountPrincipal account, long ledgerId) {
        LedgerRow ledger = ledgers.findActiveLedger(account.accountId(), ledgerId);
        if (ledger == null) throw ledgerUnavailable();
        return ledger;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void lockActiveLedgerForWrite(AccountPrincipal account, long ledgerId) {
        requireActiveLedgerForWrite(account, ledgerId);
    }

    private LedgerRow requireActiveLedgerForWrite(AccountPrincipal account, long ledgerId) {
        // 先核验会话并锁定账号，再锁当前账号的正常账本，让改名与删除串行执行。
        accounts.requireActiveSessionForWrite(account);
        LedgerRow ledger = ledgers.lockActiveLedger(account.accountId(), ledgerId);
        if (ledger == null) {
            throw ledgerUnavailable();
        }
        return ledger;
    }

    private static ApiException ledgerUnavailable() {
        return new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "资源不存在", List.of());
    }

    private static ApiException ledgerNameTaken() {
        // 唯一索引同时覆盖正常账本与回收站，也负责并发请求的名称判重。
        return new ApiException(HttpStatus.CONFLICT, "LEDGER_NAME_TAKEN", "账本名称已存在", List.of());
    }

    static LocalDateTime trashCutoff(LocalDateTime now) {
        return now.minusDays(TRASH_RETENTION_DAYS);
    }

    static LocalDateTime utcNow() {
        return LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }

    private void initializeCategories(long ledgerId, LocalDateTime now) {
        var parents = DEFAULT_CATEGORIES.stream()
                .map(group -> new LedgerCategory(ledgerId, null, group.entryType(), group.name(), now))
                .toList();
        categories.insert(parents);

        // 一级分类插入后取得生成的 ID，才能把二级分类关联到本账本的父分类。
        List<LedgerCategory> children = new ArrayList<>();
        for (int index = 0; index < DEFAULT_CATEGORIES.size(); index++) {
            CategoryGroup group = DEFAULT_CATEGORIES.get(index);
            long parentId = parents.get(index).getId();
            for (String name : group.children()) {
                children.add(new LedgerCategory(ledgerId, parentId, group.entryType(), name, now));
            }
        }
        categories.insert(children);
    }

    private record CategoryGroup(int entryType, String name, List<String> children) {
    }

    record TrashedLedger(long id, String name, LocalDateTime deletedAt, long remainingDays) {
    }
}
