package com.airexon.trainertrack.face;

import java.time.Instant;
import java.util.List;

import com.airexon.trainertrack.session.dto.SessionDtos.SessionResponse;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public final class FaceDtos {

    private FaceDtos() {
    }

    public static final int DESCRIPTOR_LENGTH = 128;

    public record EnrollRequest(
            @NotNull(message = "Face data is required")
            @Size(min = DESCRIPTOR_LENGTH, max = DESCRIPTOR_LENGTH, message = "Face data is incomplete") List<Double> descriptor,
            @AssertTrue(message = "Consent is required to use face clock-in") boolean consent) {
    }

    /** Location is optional so clock-out always works; a missing fix is flagged like any clock-out. */
    public record FaceClockRequest(
            @NotNull(message = "Face data is required")
            @Size(min = DESCRIPTOR_LENGTH, max = DESCRIPTOR_LENGTH, message = "Face data is incomplete") List<Double> descriptor,
            @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
            @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude,
            @PositiveOrZero Double accuracy) {
    }

    public record FaceStatus(boolean enrolled, Instant enrolledAt, boolean required) {
    }

    public enum Action { IN, OUT }

    public record FaceClockResponse(Action action, SessionResponse session) {
    }
}
