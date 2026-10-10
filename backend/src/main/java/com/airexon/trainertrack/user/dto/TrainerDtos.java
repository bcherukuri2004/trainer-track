package com.airexon.trainertrack.user.dto;

import java.time.Instant;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class TrainerDtos {

    private TrainerDtos() {
    }

    static final String PHONE_REGEX = "^$|^[+0-9][0-9 ()-]{6,29}$";

    public record CreateTrainerRequest(
            @NotBlank(message = "Name is required") @Size(max = 120) String fullName,
            @NotBlank(message = "Email is required") @Email(message = "Email is invalid") @Size(max = 160) String email,
            @Size(max = 30) @Pattern(regexp = PHONE_REGEX, message = "Phone number is invalid") String phone,
            @NotBlank(message = "Password is required") @Size(max = 200) String password) {
    }

    public record UpdateTrainerRequest(
            @NotBlank(message = "Name is required") @Size(max = 120) String fullName,
            @NotBlank(message = "Email is required") @Email(message = "Email is invalid") @Size(max = 160) String email,
            @Size(max = 30) @Pattern(regexp = PHONE_REGEX, message = "Phone number is invalid") String phone) {
    }

    public record StatusRequest(@NotNull(message = "active is required") Boolean active) {
    }

    public record ResetPasswordRequest(@NotBlank(message = "Password is required") @Size(max = 200) String newPassword) {
    }

    public record TrainerResponse(Long id, String fullName, String email, String phone, boolean active,
            Instant lastLoginAt, Instant createdAt) {
    }

    public record TrainerDetailResponse(TrainerResponse trainer, long totalSessions, long completedSessions,
            long totalDurationSeconds, Long activeSessionId, Instant lastSessionAt, long failedVerifications) {
    }
}
