package com.airexon.trainertrack.report;

public enum ReportType {
    DAILY_SUMMARY("daily-summary", "Daily Session Summary"),
    SESSIONS("sessions", "Session Report"),
    TRAINER_ACTIVITY("trainer-activity", "Trainer Activity Report"),
    BRANCH_ACTIVITY("branch-activity", "Branch Activity Report"),
    VERIFICATIONS("verifications", "Verification Report");

    private final String slug;
    private final String title;

    ReportType(String slug, String title) {
        this.slug = slug;
        this.title = title;
    }

    public String slug() {
        return slug;
    }

    public String title() {
        return title;
    }

    public static ReportType fromSlug(String slug) {
        for (ReportType t : values()) {
            if (t.slug.equalsIgnoreCase(slug)) {
                return t;
            }
        }
        return null;
    }
}
