package com.ledgerlite.modules.entry;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ledgerlite.common.api.ApiException;
import com.ledgerlite.common.api.ApiIds;
import com.ledgerlite.common.api.ApiResponse;
import com.ledgerlite.modules.account.AccountPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

@RestController
@RequestMapping("/api/ledgers/{ledgerId}")
public class EntryController {
    private static final Logger LOG = LoggerFactory.getLogger(EntryController.class);
    private static final String XLSX_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final int MAX_DELETION_BODY_BYTES = 512 * 1024;
    private final EntryService service;
    private final ObjectMapper json;

    EntryController(EntryService service, ObjectMapper json) {
        this.service = service;
        this.json = json;
    }

    @GetMapping("/entries")
    public ApiResponse<EntryService.EntryPage> list(@AuthenticationPrincipal AccountPrincipal account,
            @PathVariable String ledgerId, @RequestParam MultiValueMap<String, String> query) {
        return ApiResponse.success(service.list(account, ledgerId(ledgerId), EntryInput.listing(query)));
    }

    @GetMapping("/entries/export")
    public void export(@AuthenticationPrincipal AccountPrincipal account, @PathVariable String ledgerId,
            @RequestParam MultiValueMap<String, String> query, HttpServletResponse response) {
        long id = ledgerId(ledgerId);
        var filters = EntryInput.exportFilters(query);
        Path file = null;
        try {
            file = Files.createTempFile("ledger-entries-", ".xlsx");
            EntryService.ExportMetadata metadata;
            try (var output = Files.newOutputStream(file)) {
                metadata = service.export(account, id, filters, output);
            }
            sendExport(response, file, metadata);
        } catch (ApiException exception) {
            throw exception;
        } catch (IOException | RuntimeException exception) {
            LOG.warn("Entry export failed: {}", exception.getClass().getSimpleName());
            if (!response.isCommitted()) {
                response.reset();
                throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "EXPORT_FAILED", "流水导出失败", List.of());
            }
        } finally {
            if (file != null) {
                try {
                    Files.deleteIfExists(file);
                } catch (IOException exception) {
                    LOG.warn("Could not remove temporary entry export: {}", exception.getClass().getSimpleName());
                }
            }
        }
    }

    private static void sendExport(HttpServletResponse response, Path file, EntryService.ExportMetadata metadata)
            throws IOException {
        String date = LocalDate.now(EntryInput.BEIJING).format(DateTimeFormatter.BASIC_ISO_DATE);
        String name = metadata.ledgerName() + "_流水导出_" + date + ".xlsx";
        String encodedName = UriUtils.encode(name, StandardCharsets.UTF_8);
        try (var input = Files.newInputStream(file)) {
            response.setContentLengthLong(Files.size(file));
            response.setContentType(XLSX_TYPE);
            response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
            response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                    "attachment; filename=\"ledger_entries_" + date + ".xlsx\"; filename*=UTF-8''" + encodedName);
            response.setHeader("X-Contains-Text-Amounts", Boolean.toString(metadata.containsTextAmounts()));
            input.transferTo(response.getOutputStream());
        }
    }

    @PostMapping(path = "/entries", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<EntryService.EntryView> create(@AuthenticationPrincipal AccountPrincipal account,
            @PathVariable String ledgerId, @RequestBody JsonNode body) {
        return ApiResponse.success(service.create(account, ledgerId(ledgerId), EntryInput.changes(body, true)));
    }

    @PatchMapping(path = "/entries/{entryId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ApiResponse<EntryService.EntryView> update(@AuthenticationPrincipal AccountPrincipal account,
            @PathVariable String ledgerId, @PathVariable String entryId, @RequestBody JsonNode body) {
        return ApiResponse.success(service.update(account, ledgerId(ledgerId), entryId(entryId), EntryInput.changes(body, false)));
    }

    @DeleteMapping("/entries/{entryId}")
    public ApiResponse<Void> delete(@AuthenticationPrincipal AccountPrincipal account,
            @PathVariable String ledgerId, @PathVariable String entryId) {
        service.delete(account, ledgerId(ledgerId), entryId(entryId));
        return ApiResponse.success(null);
    }

    @PostMapping(path = "/entry-selections", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ApiResponse<EntryService.Selection> select(@AuthenticationPrincipal AccountPrincipal account,
            @PathVariable String ledgerId, @RequestBody JsonNode body) {
        return ApiResponse.success(service.select(account, ledgerId(ledgerId), EntryInput.selection(body)));
    }

    @PostMapping(path = "/entry-deletions", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ApiResponse<EntryService.Deletion> deleteMany(@AuthenticationPrincipal AccountPrincipal account,
            @PathVariable String ledgerId, HttpServletRequest request) {
        return ApiResponse.success(service.deleteMany(account, ledgerId(ledgerId),
                EntryInput.deletionIds(readDeletionBody(request))));
    }

    private JsonNode readDeletionBody(HttpServletRequest request) {
        try {
            // 实际读取字节数，分块传输同样受限。512 KiB 可容纳 1 万个最长 ID。
            byte[] bytes = request.getInputStream().readNBytes(MAX_DELETION_BODY_BYTES + 1);
            if (bytes.length > MAX_DELETION_BODY_BYTES) {
                throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "PAYLOAD_TOO_LARGE", "请求体过大", List.of());
            }
            if (bytes.length == 0) throw ApiException.validationFailed(List.of());
            return json.readTree(bytes);
        } catch (IOException exception) {
            throw ApiException.validationFailed(List.of());
        }
    }

    @GetMapping("/categories")
    public ApiResponse<EntryService.CategoryTree> categories(@AuthenticationPrincipal AccountPrincipal account,
            @PathVariable String ledgerId, @RequestParam MultiValueMap<String, String> query) {
        var types = query.get("entryType");
        if (query.size() != 1 || types == null || types.size() != 1) {
            throw EntryInput.invalid("entryType", "请提交一个收支类型");
        }
        return ApiResponse.success(service.categoryTree(account, ledgerId(ledgerId), EntryInput.entryType(types.get(0))));
    }

    private static long ledgerId(String value) {
        return ApiIds.parse(value, "ledgerId", "账本 ID 格式错误");
    }

    private static long entryId(String value) {
        return ApiIds.parse(value, "entryId", "流水 ID 格式错误");
    }
}
