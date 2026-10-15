package com.airexon.trainertrack.assignment;

import java.time.LocalDate;
import java.time.LocalTime;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class AssignmentDtos {

    private AssignmentDtos() {
    }

    public enum AssignmentStatus {
        /** A future day. */
        UPCOMING,
        /** Today, not clocked in yet. */
        TODAY,
        /** The trainer clocked in at this branch on this day. */
        DONE,
        /** The day passed without a clock-in here. */
        MISSED
    }

    public record AssignmentRequest(
            @NotNull(message = "Trainer is required") Long trainerId,
            @NotNull(message = "Branch is required") Long branchId,
            @NotNull(message = "Date is required") LocalDate date,
            LocalTime startTime,
            @Size(max = 200, message = "Topic must be at most 200 characters") String topic,
            @Size(max = 500, message = "Notes must be at most 500 characters") String notes) {
    }

    public record AssignmentResponse(Long id, Long trainerId, String trainerName, Long branchId, String branchCode,
            String branchName, String branchAddress, double branchLatitude, double branchLongitude, LocalDate date,
            LocalTime startTime, String topic, String notes, AssignmentStatus status, Long sessionId) {
    }
}
