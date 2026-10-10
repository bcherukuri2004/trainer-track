package com.airexon.trainertrack.unit;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import com.airexon.trainertrack.report.ReportTable;
import com.airexon.trainertrack.report.ReportWriters;

class ReportWritersTest {

    private static ReportTable table(List<List<Object>> rows) {
        return new ReportTable("Test Report", "2026-01-01", "2026-01-31", List.of("Name", "Count", "Note"), rows);
    }

    @Test
    void csvHasBomHeaderAndCrlf() {
        String csv = new String(ReportWriters.csv(table(List.of(Arrays.asList("A", 1, null)))), StandardCharsets.UTF_8);
        assertThat(csv).startsWith("﻿Name,Count,Note\r\n");
        assertThat(csv).endsWith("A,1,\r\n");
    }

    @Test
    void csvQuotesCommasQuotesAndNewlines() {
        String csv = new String(ReportWriters.csv(table(List.of(Arrays.asList("a,b", "say \"hi\"", "line1\nline2")))),
                StandardCharsets.UTF_8);
        assertThat(csv).contains("\"a,b\",\"say \"\"hi\"\"\",\"line1\nline2\"");
    }

    @Test
    void csvNeutralisesFormulaInjection() {
        String csv = new String(ReportWriters.csv(table(List.of(
                Arrays.asList("=HYPERLINK(\"http://evil\")", "+1+1", "@SUM(A1)"),
                Arrays.asList("-2+3", "\tx", "safe")))), StandardCharsets.UTF_8);
        assertThat(csv).contains("'=HYPERLINK").contains("'+1+1").contains("'@SUM(A1)").contains("'-2+3")
                .contains("'\tx");
    }

    @Test
    void csvKeepsNegativeNumbersAsNumbers() {
        String csv = new String(ReportWriters.csv(table(List.of(Arrays.asList("x", -5, -1.5)))), StandardCharsets.UTF_8);
        assertThat(csv).contains("x,-5,-1.5\r\n");
    }

    @Test
    void csvKeepsUnicode() {
        String csv = new String(ReportWriters.csv(table(List.of(Arrays.asList("శ్రీనివాస్ – café", 1, null)))),
                StandardCharsets.UTF_8);
        assertThat(csv).contains("శ్రీనివాస్ – café");
    }

    @Test
    void xlsxIsReadableAndStoresFormulasAsText() throws Exception {
        byte[] bytes = ReportWriters.xlsx(table(List.of(Arrays.asList("=1+1", 42, null))));
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            Sheet s = wb.getSheetAt(0);
            assertThat(s.getRow(0).getCell(0).getStringCellValue()).contains("Test Report").contains("2026-01-01");
            assertThat(s.getRow(2).getCell(1).getStringCellValue()).isEqualTo("Count");
            assertThat(s.getRow(3).getCell(0).getCellType()).isEqualTo(CellType.STRING);
            assertThat(s.getRow(3).getCell(0).getStringCellValue()).isEqualTo("=1+1");
            assertThat(s.getRow(3).getCell(1).getNumericCellValue()).isEqualTo(42.0);
            assertThat(s.getRow(3).getCell(2)).isNull();
        }
    }

    @Test
    void xlsxColumnsAreSizedToContentWithACap() throws Exception {
        byte[] bytes = ReportWriters.xlsx(table(List.of(Arrays.asList("short", 1, "y".repeat(500)))));
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            Sheet s = wb.getSheetAt(0);
            assertThat(s.getColumnWidth(0)).isEqualTo((5 + 2) * 256); // "short"
            assertThat(s.getColumnWidth(2)).isEqualTo((60 + 2) * 256); // capped
        }
    }

    @Test
    void largeXlsxExportIsFast() {
        List<List<Object>> rows = new ArrayList<>();
        for (int i = 0; i < 50_000; i++) {
            rows.add(Arrays.asList("Trainer number " + i, i, "Some branch name, Hyderabad"));
        }
        long t = System.nanoTime();
        assertThat(ReportWriters.xlsx(table(rows))).isNotEmpty();
        assertThat((System.nanoTime() - t) / 1_000_000).isLessThan(10_000);
    }

    @Test
    void xlsxHandlesEmptyAndLargeTablesAndHugeCells() throws Exception {
        assertThat(ReportWriters.xlsx(table(List.of()))).isNotEmpty();
        List<List<Object>> rows = new ArrayList<>();
        for (int i = 0; i < 5000; i++) {
            rows.add(Arrays.asList("row" + i, i, "x".repeat(i == 0 ? 40_000 : 3)));
        }
        byte[] bytes = ReportWriters.xlsx(table(rows));
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            assertThat(wb.getSheetAt(0).getLastRowNum()).isEqualTo(3 + 4999);
            assertThat(wb.getSheetAt(0).getRow(3).getCell(2).getStringCellValue()).hasSize(32_767);
        }
    }
}
