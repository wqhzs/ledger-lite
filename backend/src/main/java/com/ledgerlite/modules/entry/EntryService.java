package com.ledgerlite.modules.entry;

import com.ledgerlite.common.api.ApiException;
import com.ledgerlite.modules.account.AccountPrincipal;
import com.ledgerlite.modules.entry.EntryInput.Changes;
import com.ledgerlite.modules.entry.EntryInput.Filter;
import com.ledgerlite.modules.entry.EntryMapper.CategoryRef;
import com.ledgerlite.modules.entry.EntryMapper.EntryRow;
import com.ledgerlite.modules.ledger.LedgerService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

@Service
public class EntryService {
    private static final int PAGE_SIZE = 20;
    private static final int DELETE_SEGMENT_SIZE = 500;
    private static final int EXPORT_BATCH_SIZE = 1000;
    private static final DateTimeFormatter OCCURRED_AT = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ssXXX");

    private final LedgerService ledgers;
    private final EntryMapper entries;

    EntryService(LedgerService ledgers, EntryMapper entries) {
        this.ledgers = ledgers;
        this.entries = entries;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public EntryPage list(AccountPrincipal account, long ledgerId, EntryInput.Listing query) {
        ledgers.requireActiveLedger(account, ledgerId);
        Filter filter = query.filter();
        boolean parentCategory = isParentFilter(ledgerId, filter);
        // 统计和分页共用同一个数据库读视图，避免并发写入导致页码和合计不一致。
        var totals = entries.totals(ledgerId, filter, parentCategory);
        long pages = totals.total() / PAGE_SIZE + (totals.total() % PAGE_SIZE == 0 ? 0 : 1);
        long page = Math.min(query.page(), Math.max(1, pages));
        List<EntryView> items = totals.total() == 0 ? List.of()
                : entries.list(ledgerId, filter, parentCategory, PAGE_SIZE, (page - 1) * PAGE_SIZE)
                        .stream().map(EntryService::view).toList();
        var summary = new Summary(money(totals.income()), money(totals.expense()),
                money(totals.income().subtract(totals.expense())));
        return new EntryPage(items, page, PAGE_SIZE, totals.total(), pages, summary);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Selection select(AccountPrincipal account, long ledgerId, Filter filter) {
        ledgers.requireActiveLedger(account, ledgerId);
        boolean parentCategory = isParentFilter(ledgerId, filter);
        return new Selection(entries.selectIds(ledgerId, filter, parentCategory).stream().map(String::valueOf).toList());
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ExportMetadata export(AccountPrincipal account, long ledgerId, Filter filter, OutputStream output)
            throws IOException {
        String ledgerName = ledgers.activeLedgerName(account, ledgerId);
        boolean parentCategory = isParentFilter(ledgerId, filter);
        // 所有批次读取同一数据库快照。游标逐批关闭，避免在 MyBatis 会话中累计结果。
        try (var workbook = new EntryWorkbook()) {
            EntryRow last = null;
            int batchSize;
            do {
                batchSize = 0;
                try (var batch = entries.exportBatch(ledgerId, filter, parentCategory, last, EXPORT_BATCH_SIZE)) {
                    for (EntryRow row : batch) {
                        workbook.append(row);
                        last = row;
                        batchSize++;
                    }
                }
            } while (batchSize == EXPORT_BATCH_SIZE);
            if (last == null) {
                throw new ApiException(HttpStatus.CONFLICT, "EXPORT_EMPTY", "没有符合条件的流水可导出", List.of());
            }
            workbook.write(output);
            return new ExportMetadata(ledgerName, workbook.containsTextAmounts());
        }
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CategoryTree categoryTree(AccountPrincipal account, long ledgerId, int type) {
        ledgers.requireActiveLedger(account, ledgerId);
        var rows = entries.categories(ledgerId, type);
        var childrenByParent = new HashMap<Long, List<EntryMapper.CategoryRow>>();
        for (var row : rows) {
            if (row.parentId() != null) {
                childrenByParent.computeIfAbsent(row.parentId(), id -> new ArrayList<>()).add(row);
            }
        }
        List<CategoryNode> items = new ArrayList<>();
        for (var row : rows) {
            if (row.parentId() != null) continue;
            var children = childrenByParent.getOrDefault(row.id(), List.of());
            BigDecimal amount = children.stream().map(EntryMapper.CategoryRow::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
            String parentId = Long.toString(row.id());
            items.add(new CategoryNode(parentId, null, type, row.name(), money(amount), children.stream()
                    .map(child -> new CategoryChild(Long.toString(child.id()), parentId, type, child.name(), money(child.amount())))
                    .toList()));
        }
        return new CategoryTree(items);
    }

    @Transactional
    public EntryView create(AccountPrincipal account, long ledgerId, Changes changes) {
        ledgers.lockActiveLedgerForWrite(account, ledgerId);
        CategoryRef category = requireWritableCategory(ledgerId, changes.categoryId(), changes.entryType());
        Instant now = Instant.now();
        long occurredAt = changes.occurredAt() == null ? now.getEpochSecond() : changes.occurredAt();
        var row = new LedgerEntry(ledgerId, category.id(), changes.entryType(), changes.amount(), occurredAt,
                changes.remark(), utc(now));
        entries.insert(row);
        return view(new EntryRow(row.getId(), changes.entryType(), changes.amount(), category.id(), category.name(),
                occurredAt, changes.remark()));
    }

    @Transactional
    public EntryView update(AccountPrincipal account, long ledgerId, long entryId, Changes changes) {
        // 同账本的流水写入先拿账本行锁，再复核分类与流水，和批删共享锁顺序。
        ledgers.lockActiveLedgerForWrite(account, ledgerId);
        EntryRow current = activeEntry(ledgerId, entryId);
        CategoryRef category = requireWritableCategory(ledgerId,
                changes.categoryId() == null ? current.categoryId() : changes.categoryId(), current.entryType());
        var updated = new EntryRow(entryId, current.entryType(),
                changes.amount() == null ? current.amount() : changes.amount(), category.id(), category.name(),
                changes.occurredAt() == null ? current.occurredAt() : changes.occurredAt(),
                changes.hasRemark() ? changes.remark() : current.remark());
        entries.updateEntry(ledgerId, updated, utc(Instant.now()));
        return view(updated);
    }

    @Transactional
    public void delete(AccountPrincipal account, long ledgerId, long entryId) {
        ledgers.lockActiveLedgerForWrite(account, ledgerId);
        activeEntry(ledgerId, entryId);
        entries.softDelete(ledgerId, List.of(entryId), utc(Instant.now()));
    }

    @Transactional
    public Deletion deleteMany(AccountPrincipal account, long ledgerId, List<Long> ids) {
        ledgers.lockActiveLedgerForWrite(account, ledgerId);
        // 先验证整批归属，再更新；分段仅控制 SQL 参数数量，所有段在同一事务提交。
        for (int index = 0; index < ids.size(); index += DELETE_SEGMENT_SIZE) {
            var segment = ids.subList(index, Math.min(ids.size(), index + DELETE_SEGMENT_SIZE));
            if (entries.countOwned(ledgerId, segment) != segment.size()) throw notFound();
        }
        LocalDateTime now = utc(Instant.now());
        int deleted = 0;
        for (int index = 0; index < ids.size(); index += DELETE_SEGMENT_SIZE) {
            deleted += entries.softDelete(ledgerId, ids.subList(index, Math.min(ids.size(), index + DELETE_SEGMENT_SIZE)), now);
        }
        return new Deletion(deleted);
    }

    private boolean isParentFilter(long ledgerId, Filter filter) {
        if (filter.categoryId() == null) return false;
        CategoryRef category = entries.findCategory(ledgerId, filter.categoryId());
        if (category == null) throw EntryInput.invalid("categoryId", "分类不可用");
        return category.parentId() == null;
    }

    private CategoryRef requireWritableCategory(long ledgerId, long categoryId, int type) {
        CategoryRef category = entries.findCategory(ledgerId, categoryId);
        if (category == null || category.parentId() == null || category.entryType() != type) {
            throw EntryInput.invalid("categoryId", "请选择对应收支类型的二级分类");
        }
        return category;
    }

    private EntryRow activeEntry(long ledgerId, long entryId) {
        EntryRow row = entries.findActive(ledgerId, entryId);
        if (row == null) throw notFound();
        return row;
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "资源不存在", List.of());
    }

    private static LocalDateTime utc(Instant time) {
        return LocalDateTime.ofInstant(time.truncatedTo(ChronoUnit.MICROS), ZoneOffset.UTC);
    }

    private static String money(BigDecimal amount) {
        return amount.setScale(2).toPlainString();
    }

    private static EntryView view(EntryRow row) {
        return new EntryView(Long.toString(row.id()), row.entryType(), money(row.amount()),
                Long.toString(row.categoryId()), row.categoryName(),
                Instant.ofEpochSecond(row.occurredAt()).atOffset(EntryInput.BEIJING).format(OCCURRED_AT), row.remark());
    }

    public record EntryView(String id, int entryType, String amount, String categoryId, String categoryName,
                            String occurredAt, String remark) {
    }

    public record EntryPage(List<EntryView> items, long page, int pageSize, long total, long totalPages, Summary summary) {
    }

    public record Summary(String income, String expense, String balance) {
    }

    public record Selection(List<String> entryIds) {
    }

    public record ExportMetadata(String ledgerName, boolean containsTextAmounts) {
    }

    public record Deletion(int deletedCount) {
    }

    public record CategoryTree(List<CategoryNode> items) {
    }

    public record CategoryNode(String id, String parentCategoryId, int entryType, String name, String amount,
                               List<CategoryChild> children) {
    }

    public record CategoryChild(String id, String parentCategoryId, int entryType, String name, String amount) {
    }
}
