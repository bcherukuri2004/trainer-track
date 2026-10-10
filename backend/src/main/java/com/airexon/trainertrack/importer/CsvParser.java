package com.airexon.trainertrack.importer;

import java.util.ArrayList;
import java.util.List;

/**
 * Small RFC 4180 CSV reader: quoted fields (with commas, quotes and newlines inside), CRLF or LF line
 * endings, a leading UTF-8 BOM, and blank lines are all handled. Malformed input raises an error
 * naming the line.
 */
public final class CsvParser {

    private CsvParser() {
    }

    public static final class CsvException extends RuntimeException {
        public CsvException(String message) {
            super(message);
        }
    }

    /** Returns rows of fields. Completely blank lines are skipped. */
    public static List<List<String>> parse(String text) {
        List<List<String>> rows = new ArrayList<>();
        if (text == null) {
            return rows;
        }
        String s = text.startsWith("﻿") ? text.substring(1) : text;
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean inQuotes = false;
        boolean fieldWasQuoted = false;
        int line = 1;
        int quoteStartLine = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < s.length() && s.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    if (c == '\n') {
                        line++;
                    }
                    field.append(c);
                }
                continue;
            }
            switch (c) {
                case '"' -> {
                    if (fieldWasQuoted) {
                        throw new CsvException("Line " + line + ": text after a closing quote");
                    }
                    if (field.length() > 0) {
                        // A quote inside an unquoted field (e.g. 6" screen) is literal, as Excel reads it.
                        field.append('"');
                    } else {
                        inQuotes = true;
                        fieldWasQuoted = true;
                        quoteStartLine = line;
                    }
                }
                case ',' -> {
                    row.add(field.toString());
                    field.setLength(0);
                    fieldWasQuoted = false;
                }
                case '\r' -> {
                    // handled with the following \n; a lone \r also ends the line
                    if (i + 1 < s.length() && s.charAt(i + 1) == '\n') {
                        continue;
                    }
                    endRow(rows, row, field, fieldWasQuoted);
                    row = new ArrayList<>();
                    field.setLength(0);
                    fieldWasQuoted = false;
                    line++;
                }
                case '\n' -> {
                    endRow(rows, row, field, fieldWasQuoted);
                    row = new ArrayList<>();
                    field.setLength(0);
                    fieldWasQuoted = false;
                    line++;
                }
                default -> {
                    if (fieldWasQuoted) {
                        throw new CsvException("Line " + line + ": text after a closing quote");
                    }
                    field.append(c);
                }
            }
        }
        if (inQuotes) {
            throw new CsvException("Line " + quoteStartLine + ": a quoted field is never closed");
        }
        endRow(rows, row, field, fieldWasQuoted);
        return rows;
    }

    private static void endRow(List<List<String>> rows, List<String> row, StringBuilder field, boolean quoted) {
        row.add(field.toString());
        boolean blank = !quoted && row.stream().allMatch(String::isBlank);
        if (!blank) {
            rows.add(row);
        }
    }
}
