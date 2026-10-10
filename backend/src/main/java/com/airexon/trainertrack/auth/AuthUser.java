package com.airexon.trainertrack.auth;

import com.airexon.trainertrack.user.Role;

/** The authenticated caller, available in controllers via {@code @AuthenticationPrincipal}. */
public record AuthUser(Long id, String email, String fullName, Role role) {
}
