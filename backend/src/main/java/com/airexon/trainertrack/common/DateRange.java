package com.airexon.trainertrack.common;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

/** An inclusive local-date range converted to a half-open UTC instant range [start, end). */
public record DateRange(Instant start, Instant end) {

    public static final int MAX_DAYS = 366;

    public static DateRange of(LocalDate from, LocalDate to, ZoneId zone) {
        if (from == null || to == null) {
            throw ApiException.badRequest("INVALID_DATE_RANGE", "Both 'from' and 'to' dates are required");
        }
        if (to.isBefore(from)) {
            throw ApiException.badRequest("INVALID_DATE_RANGE", "'to' must not be before 'from'");
        }
        if (ChronoUnit.DAYS.between(from, to) >= MAX_DAYS) {
            throw ApiException.badRequest("INVALID_DATE_RANGE", "Date range cannot exceed " + MAX_DAYS + " days");
        }
        return new DateRange(from.atStartOfDay(zone).toInstant(), to.plusDays(1).atStartOfDay(zone).toInstant());
    }

    /** Like {@link #of} but each bound is optional, for list filters. */
    public static DateRange optional(LocalDate from, LocalDate to, ZoneId zone) {
        if (from != null && to != null && to.isBefore(from)) {
            throw ApiException.badRequest("INVALID_DATE_RANGE", "'to' must not be before 'from'");
        }
        return new DateRange(from == null ? null : from.atStartOfDay(zone).toInstant(),
                to == null ? null : to.plusDays(1).atStartOfDay(zone).toInstant());
    }
}
