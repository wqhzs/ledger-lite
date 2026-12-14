package com.ledgerlite.modules.entry;

import org.apache.poi.ss.SpreadsheetVersion;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.xssf.streaming.SXSSFSheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.List;

final class EntryWorkbook implements AutoCloseable {
    private static final List<String> HEADERS = List.of("金额", "收支类型", "分类", "发生时间", "备注");
    private static final DateTimeFormatter OCCURRED_AT = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss")
            .withZone(EntryInput.BEIJING);

    private final SXSSFWorkbook workbook = new SXSSFWorkbook(100);
    private final CellStyle amountStyle = workbook.createCellStyle();
    private final CellStyle remarkStyle = workbook.createCellStyle();
    private final int sheetRowLimit;
    private SXSSFSheet sheet;
    private int nextRow;
    private boolean containsTextAmounts;

    EntryWorkbook() {
        this(SpreadsheetVersion.EXCEL2007.getMaxRows());
    }

    EntryWorkbook(int sheetRowLimit) {
        this.sheetRowLimit = sheetRowLimit;
        workbook.setCompressTempFiles(true);
        amountStyle.setDataFormat(workbook.createDataFormat().getFormat("0.00"));
        remarkStyle.setWrapText(true);
    }

    void append(EntryMapper.EntryRow entry) {
        if (sheet == null || nextRow == sheetRowLimit) {
            startSheet();
        }
        var row = sheet.createRow(nextRow++);
        var amountCell = row.createCell(0);
        BigDecimal amount = entry.amount();
        double number = amount.doubleValue();
        // Excel 只保留 15 位有效数字。写入前同时验证转换后的值仍精确到分。
        if (amount.stripTrailingZeros().precision() <= 15 && BigDecimal.valueOf(number).compareTo(amount) == 0) {
            amountCell.setCellValue(number);
            amountCell.setCellStyle(amountStyle);
        } else {
            amountCell.setCellValue(amount.setScale(2).toPlainString());
            containsTextAmounts = true;
        }
        row.createCell(1).setCellValue(entry.entryType() == 1 ? "收入" : "支出");
        row.createCell(2).setCellValue(entry.categoryName());
        row.createCell(3).setCellValue(OCCURRED_AT.format(Instant.ofEpochSecond(entry.occurredAt())));
        var remark = row.createCell(4);
        remark.setCellValue(entry.remark());
        remark.setCellStyle(remarkStyle);
    }

    private void startSheet() {
        sheet = workbook.createSheet("流水 " + (workbook.getNumberOfSheets() + 1));
        var header = sheet.createRow(0);
        for (int index = 0; index < HEADERS.size(); index++) {
            header.createCell(index).setCellValue(HEADERS.get(index));
        }
        sheet.setColumnWidth(0, 24 * 256);
        sheet.setColumnWidth(3, 23 * 256);
        sheet.setColumnWidth(4, 44 * 256);
        nextRow = 1;
    }

    boolean containsTextAmounts() {
        return containsTextAmounts;
    }

    void write(OutputStream output) throws IOException {
        workbook.write(output);
    }

    @Override
    public void close() throws IOException {
        workbook.close();
    }
}
