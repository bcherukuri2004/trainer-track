package com.airexon.trainertrack.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import com.airexon.trainertrack.common.ApiException;
import com.airexon.trainertrack.common.DateRange;
import com.airexon.trainertrack.user.PasswordPolicy;

class DateRangeAndPasswordTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    @Test
    void convertsLocalDaysToUtcHalfOpenRange() {
        DateRange r = DateRange.of(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 1), IST);
        assertThat(r.start()).isEqualTo(Instant.parse("2026-09-30T18:30:00Z"));
        assertThat(r.end()).isEqualTo(Instant.parse("2026-10-01T18:30:00Z"));
    }

    @Test
    void rejectsBadRanges() {
        assertThatThrownBy(() -> DateRange.of(LocalDate.of(2026, 2, 1), LocalDate.of(2026, 1, 1), IST))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> DateRange.of(null, LocalDate.of(2026, 1, 1), IST)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> DateRange.of(LocalDate.of(2025, 1, 1), LocalDate.of(2026, 1, 2), IST))
                .isInstanceOf(ApiException.class);
        assertThatCode(() -> DateRange.of(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 12, 31), IST))
                .doesNotThrowAnyException(); // leap year: 366 days is allowed
    }

    @Test
    void optionalRangeAllowsOpenEnds() {
        DateRange r = DateRange.optional(null, null, IST);
        assertThat(r.start()).isNull();
        assertThat(r.end()).isNull();
        assertThatThrownBy(() -> DateRange.optional(LocalDate.of(2026, 2, 1), LocalDate.of(2026, 1, 1), IST))
                .isInstanceOf(ApiException.class);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"short1", "allletters", "12345678", "        ", "a1"})
    void rejectsWeakPasswords(String pw) {
        assertThatThrownBy(() -> PasswordPolicy.check(pw)).isInstanceOf(ApiException.class);
    }

    @Test
    void rejectsPasswordsBcryptWouldTruncate() {
        assertThatThrownBy(() -> PasswordPolicy.check("a1" + "x".repeat(71))).isInstanceOf(ApiException.class);
    }

    @Test
    void measuresBcryptLimitInBytesNotCharacters() {
        // 30 Telugu characters = 90 UTF-8 bytes: under 72 characters but over BCrypt's 72-byte limit.
        assertThatThrownBy(() -> PasswordPolicy.check("a1" + "శ".repeat(30))).isInstanceOf(ApiException.class);
        assertThatCode(() -> PasswordPolicy.check("a1" + "శ".repeat(20))).doesNotThrowAnyException();
    }

    @Test
    void acceptsReasonablePasswords() {
        assertThatCode(() -> PasswordPolicy.check("Trainer@123")).doesNotThrowAnyException();
        assertThatCode(() -> PasswordPolicy.check("a1" + "x".repeat(70))).doesNotThrowAnyException();
    }
}
