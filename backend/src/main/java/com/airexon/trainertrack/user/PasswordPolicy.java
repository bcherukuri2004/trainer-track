package com.airexon.trainertrack.user;

import java.nio.charset.StandardCharsets;

import com.airexon.trainertrack.common.ApiException;

public final class PasswordPolicy {

    public static final int MIN_LENGTH = 8;
    public static final int MAX_BYTES = 72; // BCrypt rejects passwords longer than 72 UTF-8 bytes

    private PasswordPolicy() {
    }

    public static void check(String password) {
        if (password == null || password.length() < MIN_LENGTH || password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES
                || password.chars().noneMatch(Character::isLetter) || password.chars().noneMatch(Character::isDigit)) {
            throw ApiException.badRequest("WEAK_PASSWORD",
                    "Password must be at least 8 characters (at most 72 bytes) and contain at least one letter and one digit");
        }
    }
}
