package com.airexon.trainertrack.branch.dto;

import java.time.Instant;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class BranchDtos {

    private BranchDtos() {
    }

    public static final int MIN_RADIUS = 10;
    public static final int MAX_RADIUS = 5000;

    public record BranchRequest(
            @NotBlank(message = "Code is required")
            @Pattern(regexp = "^[A-Za-z0-9_-]{2,30}$", message = "Code must be 2-30 letters, digits, '-' or '_'")
            String code,
            @NotBlank(message = "Name is required") @Size(max = 120) String name,
            @Size(max = 255) String address,
            @NotNull(message = "Latitude is required")
            @DecimalMin(value = "-90.0", message = "Latitude must be between -90 and 90")
            @DecimalMax(value = "90.0", message = "Latitude must be between -90 and 90")
            Double latitude,
            @NotNull(message = "Longitude is required")
            @DecimalMin(value = "-180.0", message = "Longitude must be between -180 and 180")
            @DecimalMax(value = "180.0", message = "Longitude must be between -180 and 180")
            Double longitude,
            @NotNull(message = "Radius is required")
            @Min(value = MIN_RADIUS, message = "Radius must be at least " + MIN_RADIUS + " m")
            @Max(value = MAX_RADIUS, message = "Radius must be at most " + MAX_RADIUS + " m")
            Integer radiusMeters) {
    }

    public record StatusRequest(@NotNull(message = "active is required") Boolean active) {
    }

    /** Full branch view for administrators, including the QR payload to print. */
    public record BranchResponse(Long id, String code, String name, String address, double latitude, double longitude,
            int radiusMeters, boolean active, String qrPayload, Instant qrGeneratedAt, Instant createdAt) {
    }

    /** What trainers see: no QR secret. */
    public record TrainerBranchResponse(Long id, String code, String name, String address, double latitude,
            double longitude, int radiusMeters) {
    }
}
