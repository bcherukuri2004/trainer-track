package com.airexon.trainertrack.unit;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

import com.airexon.trainertrack.auth.LoginAttemptService;
import com.airexon.trainertrack.config.AppProperties;

class LoginAttemptServiceTest {

    static class MutableClock extends Clock {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private final MutableClock clock = new MutableClock();
    private final LoginAttemptService svc = new LoginAttemptService(new AppProperties(ZoneOffset.UTC, null, null,
            new AppProperties.Security(5, Duration.ofMinutes(15)), null, null, false), clock);

    @Test
    void locksAfterFiveFailuresCaseInsensitively() {
        for (int i = 0; i < 4; i++) {
            svc.recordFailure("A@x.com");
        }
        assertThat(svc.isLocked("a@x.com")).isFalse();
        svc.recordFailure(" a@X.com ");
        assertThat(svc.isLocked("a@x.com")).isTrue();
        assertThat(svc.isLocked("b@x.com")).isFalse();
    }

    @Test
    void unlocksAfterLockoutExpires() {
        for (int i = 0; i < 5; i++) {
            svc.recordFailure("a@x.com");
        }
        clock.now = clock.now.plus(Duration.ofMinutes(15)).minusSeconds(1);
        assertThat(svc.isLocked("a@x.com")).isTrue();
        clock.now = clock.now.plusSeconds(2);
        assertThat(svc.isLocked("a@x.com")).isFalse();
        svc.recordFailure("a@x.com"); // fresh window: one failure is not a lock
        assertThat(svc.isLocked("a@x.com")).isFalse();
    }

    @Test
    void successResetsCounter() {
        for (int i = 0; i < 4; i++) {
            svc.recordFailure("a@x.com");
        }
        svc.recordSuccess("a@x.com");
        svc.recordFailure("a@x.com");
        assertThat(svc.isLocked("a@x.com")).isFalse();
    }

    @Test
    void oldFailuresOutsideWindowDoNotAccumulate() {
        for (int i = 0; i < 4; i++) {
            svc.recordFailure("a@x.com");
        }
        clock.now = clock.now.plus(Duration.ofMinutes(16));
        svc.recordFailure("a@x.com");
        assertThat(svc.isLocked("a@x.com")).isFalse();
    }

    @Test
    void nullEmailDoesNotThrow() {
        svc.recordFailure(null);
        assertThat(svc.isLocked(null)).isFalse();
    }
}
