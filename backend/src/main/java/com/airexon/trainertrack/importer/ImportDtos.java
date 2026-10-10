package com.airexon.trainertrack.importer;

import java.util.List;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class ImportDtos {

    private ImportDtos() {
    }

    /** ~1 MB of CSV text; the UI reads the file in the browser and sends its contents. */
    public static final int MAX_CSV_CHARS = 1_000_000;
    public static final int MAX_ROWS = 2000;

    public record ImportRequest(
            @NotNull(message = "CSV content is required")
            @Size(max = MAX_CSV_CHARS, message = "The file is too large (max 1 MB)") String csv,
            boolean dryRun) {
    }

    /** One data row: its line number in the file, the values read, and any problems. */
    public record RowResult(int line, List<String> values, List<String> errors, String generatedPassword) {
    }

    public record ImportResult(boolean dryRun, boolean imported, int total, int valid, int invalid,
            List<String> columns, List<RowResult> rows) {
    }
}
