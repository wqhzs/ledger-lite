package com.ledgerlite.modules.ledger;

import com.ledgerlite.common.api.ApiResponse;
import com.ledgerlite.modules.account.AccountPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;

@RestController
public class LedgerController {
    private static final ZoneOffset BEIJING_OFFSET = ZoneOffset.ofHours(8);
    private static final DateTimeFormatter RECORDED_AT_FORMAT =
            DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSSSSXXX");

    private final LedgerMapper ledgers;

    LedgerController(LedgerMapper ledgers) {
        this.ledgers = ledgers;
    }

    @GetMapping("/api/ledgers")
    public ApiResponse<LedgerList> listLedgers(@AuthenticationPrincipal AccountPrincipal account) {
        var items = ledgers.findActiveByAccount(account.accountId()).stream()
                .map(row -> new LedgerView(Long.toString(row.id()), row.name(),
                        row.createdAt().atOffset(ZoneOffset.UTC).withOffsetSameInstant(BEIJING_OFFSET)
                                .format(RECORDED_AT_FORMAT)))
                .toList();
        return ApiResponse.success(new LedgerList(items));
    }

    public record LedgerList(List<LedgerView> items) {
    }

    public record LedgerView(String id, String name, String createdAt) {
    }
}
