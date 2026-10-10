package com.airexon.trainertrack.auth.dto;

import java.time.Instant;

import com.airexon.trainertrack.user.Role;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record LoginRequest(
            @NotBlank(message = "Email is required") @Size(max = 160) String email,
            @NotBlank(message = "Password is required") @Size(max = 200) String password) {
    }

    public record LoginResponse(String token, Instant expiresAt, MeResponse user) {
    }

    public record MeResponse(Long id, String fullName, String email, Role role) {
    }

    public record ChangePasswordRequest(
            @NotBlank(message = "Current password is required") @Size(max = 200) String currentPassword,
            @NotBlank(message = "New password is required") @Size(max = 200) String newPassword) {
    }
}
