package com.airexon.trainertrack.report;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.airexon.trainertrack.common.ApiException;

@RestController
@RequestMapping("/api/admin/reports")
public class ReportController {

    private static final MediaType XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final ReportService reports;

    public ReportController(ReportService reports) {
        this.reports = reports;
    }

    /** format = json (default, for on-screen preview), csv or xlsx (download). */
    @GetMapping("/{type}")
    public ResponseEntity<?> report(@PathVariable String type,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "json") String format) {
        ReportType reportType = ReportType.fromSlug(type);
        if (reportType == null) {
            throw ApiException.notFound("Report type");
        }
        ReportTable table = reports.build(reportType, from, to);
        String filename = "trainertrack-" + reportType.slug() + "-" + from + "-to-" + to;
        return switch (format.toLowerCase()) {
            case "json" -> ResponseEntity.ok(table);
            case "csv" -> download(ReportWriters.csv(table), filename + ".csv",
                    new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8));
            case "xlsx" -> download(ReportWriters.xlsx(table), filename + ".xlsx", XLSX);
            default -> throw ApiException.badRequest("INVALID_FORMAT", "format must be json, csv or xlsx");
        };
    }

    private static ResponseEntity<byte[]> download(byte[] body, String filename, MediaType type) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename).build().toString())
                .contentType(type)
                .body(body);
    }
}
