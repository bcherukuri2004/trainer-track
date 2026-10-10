package com.airexon.trainertrack.report;

import java.util.List;

/** A format-neutral report: rendered as JSON, CSV or XLSX. Cells are String, Number or null. */
public record ReportTable(String title, String from, String to, List<String> headers, List<List<Object>> rows) {
}
