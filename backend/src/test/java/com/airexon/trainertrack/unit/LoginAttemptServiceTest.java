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
            new AppProperties.Security(5, Duration.ofMinutes(15)), null, null, false, null, null), clock);

    @Test
    void allowsFiveAttemptsThenBlocks() {
        for (int i = 0; i < 5; i++) {
            assertThat(svc.tryAcquire("user:1", "1.1.1.1")).isTrue();
        }
        assertThat(svc.tryAcquire("user:1", "1.1.1.1")).isFalse();
        assertThat(svc.isLocked("user:1")).isTrue();
        assertThat(svc.tryAcquire("user:2", "1.1.1.1")).isTrue(); // other accounts unaffected
    }

    @Test
    void blockedAttemptsDoNotExtendOrCount() {
        for (int i = 0; i < 5; i++) {
            svc.tryAcquire("user:1", "1.1.1.1");
        }
        for (int i = 0; i < 50; i++) {
            assertThat(svc.tryAcquire("user:1", "1.1.1.1")).isFalse();
        }
        clock.now = clock.now.plus(Duration.ofMinutes(15));
        assertThat(svc.tryAcquire("user:1", "1.1.1.1")).isTrue();
    }

    @Test
    void successClearsTheAccount() {
        for (int i = 0; i < 4; i++) {
            svc.tryAcquire("user:1", "1.1.1.1");
        }
        svc.recordSuccess("user:1");
        for (int i = 0; i < 5; i++) {
            assertThat(svc.tryAcquire("user:1", "1.1.1.1")).isTrue();
        }
    }

    @Test
    void oneIpCannotSprayManyAccounts() {
        int allowed = 0;
        for (int i = 0; i < 200; i++) {
            if (svc.tryAcquire("email:victim" + i + "@x.com", "6.6.6.6")) {
                allowed++;
                svc.recordFailure("6.6.6.6");
            }
        }
        assertThat(allowed).isEqualTo(50);
        assertThat(svc.tryAcquire("email:new@x.com", "7.7.7.7")).isTrue(); // other IPs fine
    }

    @Test
    void successfulLoginsFromASharedOfficeIpNeverBlock() {
        for (int i = 0; i < 500; i++) {
            assertThat(svc.tryAcquire("user:" + i, "10.0.0.1")).isTrue();
            svc.recordSuccess("user:" + i);
        }
    }

    @Test
    void nullIpIsHandled() {
        assertThat(svc.tryAcquire("user:9", null)).isTrue();
    }
}
