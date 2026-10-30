package com.airexon.trainertrack.session.dto;

import java.time.Instant;
import java.util.List;

import com.airexon.trainertrack.session.EndReason;
import com.airexon.trainertrack.session.ReviewStatus;
import com.airexon.trainertrack.session.SessionStatus;
import com.airexon.trainertrack.verification.dto.VerificationDtos.GpsResult;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public final class SessionDtos {

    private SessionDtos() {
    }

    public record StartSessionRequest(
            @NotNull(message = "Latitude is required") @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
            @NotNull(message = "Longitude is required") @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude,
            @NotNull(message = "Accuracy is required") @PositiveOrZero Double accuracy) {
    }

    /** Location is optional so a trainer can always end a session; a missing fix is flagged instead. */
    public record EndSessionRequest(
            @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
            @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude,
            @PositiveOrZero Double accuracy) {
    }

    public record ReviewSessionRequest(@NotNull ReviewStatus status, @Size(max = 200) String reason) {
    }

    public record SessionResponse(Long id, Long trainerId, String trainerName, Long branchId, String branchCode,
            String branchName, SessionStatus status, String topic, Instant startedAt, Instant endedAt,
            Long durationSeconds, double startLatitude, double startLongitude, Double startAccuracyM,
            double startDistanceM, Double endLatitude, Double endLongitude, Double endAccuracyM, Double endDistanceM,
            Boolean endWithinRadius, EndReason endReason, boolean flagged, String flagReason, boolean locationErased,
            ReviewStatus reviewStatus, String reviewNote,
            Double startFaceDistance, Double endFaceDistance) {
    }

    public record EndSessionResponse(SessionResponse session, GpsResult finalCheck) {
    }

    public record TrainerDashboardResponse(SessionResponse activeSession, long sessionsToday,
            long completedSecondsThisWeek, long sessionsThisMonth, List<SessionResponse> recentSessions) {
    }
}
