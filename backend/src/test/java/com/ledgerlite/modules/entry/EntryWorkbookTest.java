package com.ledgerlite.modules.entry;

import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EntryWorkbookTest {
    @Test
    void preservesAmountsRemarksAndOrderAcrossSheets() throws Exception {
        var output = new ByteArrayOutputStream();
        try (var workbook = new EntryWorkbook(3)) {
            workbook.append(entry(3, 1, "9999999999999.99", "=2+2\n第二行"));
            assertFalse(workbook.containsTextAmounts());
            workbook.append(entry(2, 0, "10000000000000.01", null));
            workbook.append(entry(1, 0, "1.20", "续表首行"));
            assertTrue(workbook.containsTextAmounts());
            workbook.write(output);
        }

        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(output.toByteArray()))) {
            assertEquals(2, workbook.getNumberOfSheets());
            var first = workbook.getSheetAt(0);
            var second = workbook.getSheetAt(1);
            assertEquals("分类", first.getRow(0).getCell(2).getStringCellValue());
            assertEquals("分类", second.getRow(0).getCell(2).getStringCellValue());
            var numeric = first.getRow(1);
            assertEquals(CellType.NUMERIC, numeric.getCell(0).getCellType());
            assertEquals(9999999999999.99d, numeric.getCell(0).getNumericCellValue());
            assertEquals("收入", numeric.getCell(1).getStringCellValue());
            assertEquals("二级分类", numeric.getCell(2).getStringCellValue());
            assertEquals("2026-12-14 00:00:01", numeric.getCell(3).getStringCellValue());
            assertEquals(CellType.STRING, numeric.getCell(4).getCellType());
            assertEquals("=2+2\n第二行", numeric.getCell(4).getStringCellValue());
            assertEquals(CellType.STRING, first.getRow(2).getCell(0).getCellType());
            assertEquals("10000000000000.01", first.getRow(2).getCell(0).getStringCellValue());
            assertEquals("续表首行", second.getRow(1).getCell(4).getStringCellValue());
        }
    }

    private static EntryMapper.EntryRow entry(long id, int type, String amount, String remark) {
        long occurredAt = Instant.parse("2026-12-13T16:00:01Z").getEpochSecond();
        return new EntryMapper.EntryRow(id, type, new BigDecimal(amount), 1, "二级分类", occurredAt, remark);
    }
}
