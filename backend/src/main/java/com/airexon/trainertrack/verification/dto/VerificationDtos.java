package com.airexon.trainertrack.verification.dto;

import java.time.Instant;

import com.airexon.trainertrack.verification.VerificationFailure;
import com.airexon.trainertrack.verification.VerificationType;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public final class VerificationDtos {

    private VerificationDtos() {
    }

    public record GpsCheckRequest(
            @NotNull(message = "Branch is required") Long branchId,
            @NotNull(message = "Latitude is required") @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
            @NotNull(message = "Longitude is required") @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude,
            @NotNull(message = "Accuracy is required") @PositiveOrZero Double accuracy) {
    }

    public record QrCheckRequest(
            @NotNull(message = "Branch is required") Long branchId,
            @NotBlank(message = "QR code is required") @Size(max = 500) String qrPayload) {
    }

    public record GpsResult(boolean success, double distanceMeters, int radiusMeters, Double accuracyMeters,
            VerificationFailure failureReason, String message) {
    }

    public record QrResult(boolean success, VerificationFailure failureReason, String message) {
    }

    public record VerificationAttemptResponse(Long id, Instant createdAt, Long trainerId, String trainerName,
            Long branchId, String branchName, Long sessionId, VerificationType type, boolean success,
            Double latitude, Double longitude, Double accuracyMeters, Double distanceMeters,
            VerificationFailure failureReason) {
    }
}
