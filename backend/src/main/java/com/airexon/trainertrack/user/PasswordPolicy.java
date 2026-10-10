package com.airexon.trainertrack.user;

import com.airexon.trainertrack.common.ApiException;

public final class PasswordPolicy {

    public static final int MIN_LENGTH = 8;
    public static final int MAX_LENGTH = 72; // BCrypt ignores bytes beyond 72

    private PasswordPolicy() {
    }

    public static void check(String password) {
        if (password == null || password.length() < MIN_LENGTH || password.length() > MAX_LENGTH
                || password.chars().noneMatch(Character::isLetter) || password.chars().noneMatch(Character::isDigit)) {
            throw ApiException.badRequest("WEAK_PASSWORD",
                    "Password must be 8-72 characters and contain at least one letter and one digit");
        }
    }
}
