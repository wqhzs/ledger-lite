package com.ledgerlite.modules.ledger;

import com.fasterxml.jackson.databind.JsonNode;
import com.ledgerlite.common.api.ApiException;
import com.ledgerlite.common.api.ApiIds;
import com.ledgerlite.common.api.ApiResponse;
import com.ledgerlite.common.api.ApiResponse.FieldError;
import com.ledgerlite.modules.account.AccountPrincipal;
import com.ledgerlite.modules.ledger.LedgerMapper.LedgerRow;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.regex.Pattern;

@RestController
public class LedgerController {
    private static final ZoneOffset BEIJING_OFFSET = ZoneOffset.ofHours(8);
    private static final DateTimeFormatter RECORDED_AT_FORMAT =
            DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSSSSXXX");
    private static final Pattern LEDGER_NAME = Pattern.compile("[\\p{IsHan}A-Za-z0-9]{1,12}");

    private final LedgerMapper ledgers;
    private final LedgerService ledgerService;

    LedgerController(LedgerMapper ledgers, LedgerService ledgerService) {
        this.ledgers = ledgers;
        this.ledgerService = ledgerService;
    }

    @GetMapping("/api/ledgers")
    public ApiResponse<LedgerList> listLedgers(@AuthenticationPrincipal AccountPrincipal account) {
        var items = ledgers.findActiveByAccount(account.accountId()).stream()
                .map(LedgerController::toView)
                .toList();
        return ApiResponse.success(new LedgerList(items));
    }

    @PostMapping(path = "/api/ledgers", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<LedgerView> createLedger(@AuthenticationPrincipal AccountPrincipal account,
                                                 @RequestBody JsonNode body) {
        return ApiResponse.success(toView(ledgerService.createLedger(account, readName(body))));
    }

    @GetMapping("/api/ledgers/{ledgerId}")
    public ApiResponse<LedgerView> getLedger(@AuthenticationPrincipal AccountPrincipal account,
                                             @PathVariable String ledgerId) {
        return ApiResponse.success(toView(ledgerService.activeLedger(account, parseLedgerId(ledgerId))));
    }

    @PatchMapping(path = "/api/ledgers/{ledgerId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ApiResponse<LedgerView> renameLedger(@AuthenticationPrincipal AccountPrincipal account,
                                                 @PathVariable String ledgerId, @RequestBody JsonNode body) {
        return ApiResponse.success(toView(ledgerService.renameLedger(account, parseLedgerId(ledgerId), readName(body))));
    }

    @DeleteMapping("/api/ledgers/{ledgerId}")
    public ApiResponse<Void> trashLedger(@AuthenticationPrincipal AccountPrincipal account,
                                         @PathVariable String ledgerId) {
        ledgerService.trashLedger(account, parseLedgerId(ledgerId));
        return ApiResponse.success(null);
    }

    @GetMapping("/api/trashed-ledgers")
    public ApiResponse<TrashedLedgerList> listTrashedLedgers(@AuthenticationPrincipal AccountPrincipal account) {
        var items = ledgerService.listTrashedLedgers(account).stream()
                .map(ledger -> new TrashedLedgerView(Long.toString(ledger.id()), ledger.name(),
                        formatRecordedAt(ledger.deletedAt()), ledger.remainingDays()))
                .toList();
        return ApiResponse.success(new TrashedLedgerList(items));
    }

    @PostMapping("/api/trashed-ledgers/{ledgerId}/restorations")
    public ApiResponse<LedgerView> restoreLedger(@AuthenticationPrincipal AccountPrincipal account,
                                                 @PathVariable String ledgerId) {
        return ApiResponse.success(toView(ledgerService.restoreLedger(account, parseLedgerId(ledgerId))));
    }

    @DeleteMapping("/api/trashed-ledgers/{ledgerId}")
    public ApiResponse<Void> deleteTrashedLedger(@AuthenticationPrincipal AccountPrincipal account,
                                                @PathVariable String ledgerId) {
        ledgerService.deleteTrashedLedger(account, parseLedgerId(ledgerId));
        return ApiResponse.success(null);
    }

    private static long parseLedgerId(String ledgerId) {
        return ApiIds.parse(ledgerId, "ledgerId", "账本 ID 格式错误");
    }

    private static String readName(JsonNode body) {
        // 创建与改名都只接收名称，归属和删除状态由服务端管理。
        if (!body.isObject() || body.size() > (body.has("name") ? 1 : 0)) {
            throw ApiException.validationFailed(List.of());
        }
        var name = body.path("name");
        if (name.isMissingNode() || name.isNull() || (name.isTextual() && name.textValue().isEmpty())) {
            throw ApiException.validationFailed(List.of(new FieldError("name", "REQUIRED", "请输入账本名称")));
        }
        if (!name.isTextual() || !LEDGER_NAME.matcher(name.textValue()).matches()) {
            throw ApiException.validationFailed(List.of(new FieldError("name", "INVALID_FORMAT",
                    "使用 1–12 个中文、英文字母或数字")));
        }
        return name.textValue();
    }

    private static LedgerView toView(LedgerRow row) {
        return new LedgerView(Long.toString(row.id()), row.name(), formatRecordedAt(row.createdAt()));
    }

    private static String formatRecordedAt(LocalDateTime utcTime) {
        return utcTime.atOffset(ZoneOffset.UTC).withOffsetSameInstant(BEIJING_OFFSET).format(RECORDED_AT_FORMAT);
    }

    public record LedgerList(List<LedgerView> items) {
    }

    public record LedgerView(String id, String name, String createdAt) {
    }

    public record TrashedLedgerList(List<TrashedLedgerView> items) {
    }

    public record TrashedLedgerView(String id, String name, String deletedAt, long remainingDays) {
    }
}
