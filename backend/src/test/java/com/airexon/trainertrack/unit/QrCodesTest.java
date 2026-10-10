package com.airexon.trainertrack.unit;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import com.airexon.trainertrack.branch.Branch;
import com.airexon.trainertrack.branch.QrCodes;

class QrCodesTest {

    @Test
    void roundTripsAPayload() {
        String token = QrCodes.newToken();
        Branch b = new Branch("HYD-1", "Hyd", null, 1, 1, 100, token);
        assertThat(QrCodes.tokenFrom(QrCodes.payload(b))).contains(token);
    }

    @Test
    void toleratesSurroundingWhitespace() {
        String token = QrCodes.newToken();
        assertThat(QrCodes.tokenFrom("  " + QrCodes.PREFIX + "X|" + token + "\n")).contains(token);
    }

    @Test
    void tokensAreUniqueAndUrlSafe() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 1000; i++) {
            String t = QrCodes.newToken();
            assertThat(t).matches("^[A-Za-z0-9_-]{43}$");
            assertThat(seen.add(t)).isTrue();
        }
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            "hello",
            "https://example.com",
            "TRAINERTRACK|v2|HYD|abcdefghijklmnopqrstuvwxyz",
            "TRAINERTRACK|v1|",
            "TRAINERTRACK|v1|HYD",
            "TRAINERTRACK|v1||abcdefghijklmnopqrstuvwxyz",
            "TRAINERTRACK|v1|HYD|short",
            "TRAINERTRACK|v1|HYD|abcdefghijklmnopqrstuvwxyz|extra",
            "TRAINERTRACK|v1|HYD|abcdefghij'; DROP TABLE x;--",
            "trainertrack|v1|HYD|abcdefghijklmnopqrstuvwxyz"})
    void rejectsMalformedPayloads(String payload) {
        assertThat(QrCodes.tokenFrom(payload)).isEmpty();
    }

    @Test
    void rejectsOversizedPayload() {
        assertThat(QrCodes.tokenFrom(QrCodes.PREFIX + "X|" + "a".repeat(5000))).isEmpty();
    }
}
