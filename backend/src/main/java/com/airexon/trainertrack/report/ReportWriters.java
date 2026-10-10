package com.airexon.trainertrack.report;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;

public final class ReportWriters {

    /** Excel's hard limit on characters in one cell. */
    private static final int MAX_CELL_CHARS = 32_767;
    /** Widest a column is sized to, in characters; longer text wraps in Excel's own way. */
    private static final int MAX_COLUMN_CHARS = 60;

    private ReportWriters() {
    }

    public static byte[] csv(ReportTable t) {
        StringBuilder sb = new StringBuilder("﻿"); // BOM so Excel opens UTF-8 correctly
        appendRow(sb, t.headers().stream().map(h -> (Object) h).toList());
        for (List<Object> row : t.rows()) {
            appendRow(sb, row);
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static void appendRow(StringBuilder sb, List<Object> row) {
        for (int i = 0; i < row.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            Object v = row.get(i);
            if (v == null) {
                continue;
            }
            String s = v instanceof Number ? v.toString() : neutralise(v.toString());
            if (s.indexOf(',') >= 0 || s.indexOf('"') >= 0 || s.indexOf('\n') >= 0 || s.indexOf('\r') >= 0) {
                s = '"' + s.replace("\"", "\"\"") + '"';
            }
            sb.append(s);
        }
        sb.append("\r\n");
    }

    /**
     * Prevents CSV/formula injection: text starting with a formula trigger is prefixed with an
     * apostrophe so spreadsheet apps show it as text instead of executing it.
     */
    static String neutralise(String s) {
        if (!s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0)) >= 0) {
            return "'" + s;
        }
        return s;
    }

    public static byte[] xlsx(ReportTable t) {
        try (SXSSFWorkbook wb = new SXSSFWorkbook(200); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet(safeSheetName(t.title()));
            // Column widths from the longest text seen. POI's autoSizeColumn measures every cell with font
            // metrics and took ~50 s on a 50,000-row export; this is effectively free.
            int[] widest = new int[t.headers().size()];
            Font bold = wb.createFont();
            bold.setBold(true);
            CellStyle header = wb.createCellStyle();
            header.setFont(bold);

            Row title = sheet.createRow(0);
            title.createCell(0).setCellValue(t.title() + " (" + t.from() + " to " + t.to() + ")");
            title.getCell(0).setCellStyle(header);

            Row h = sheet.createRow(2);
            for (int i = 0; i < t.headers().size(); i++) {
                h.createCell(i).setCellValue(t.headers().get(i));
                h.getCell(i).setCellStyle(header);
                widest[i] = t.headers().get(i).length();
            }
            int r = 3;
            for (List<Object> row : t.rows()) {
                Row x = sheet.createRow(r++);
                for (int i = 0; i < row.size(); i++) {
                    Object v = row.get(i);
                    if (v != null && i < widest.length) {
                        widest[i] = Math.max(widest[i], Math.min(v.toString().length(), MAX_COLUMN_CHARS));
                    }
                    if (v instanceof Number n) {
                        x.createCell(i).setCellValue(n.doubleValue());
                    } else if (v != null) {
                        // setCellValue(String) always stores a string cell, so formulas never execute.
                        String s = v.toString();
                        x.createCell(i).setCellValue(s.length() > MAX_CELL_CHARS ? s.substring(0, MAX_CELL_CHARS) : s);
                    }
                }
            }
            sheet.createFreezePane(0, 3);
            for (int i = 0; i < widest.length; i++) {
                sheet.setColumnWidth(i, (Math.min(widest[i], MAX_COLUMN_CHARS) + 2) * 256);
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String safeSheetName(String s) {
        String n = s.replaceAll("[\\\\/?*\\[\\]:]", " ");
        return n.length() > 31 ? n.substring(0, 31) : n;
    }
}
