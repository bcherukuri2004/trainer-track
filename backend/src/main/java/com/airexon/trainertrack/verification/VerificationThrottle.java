package com.airexon.trainertrack.verification;

import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.airexon.trainertrack.common.ApiException;

/**
 * Caps failed GPS/QR checks per trainer, so a client hammering the check endpoints can't flood the
 * verification log (every failure is stored for admin review).
 */
@Component
public class VerificationThrottle {

    static final int MAX_FAILURES = 30;
    static final Duration WINDOW = Duration.ofMinutes(10);

    private final Clock clock;
    private final ConcurrentHashMap<Long, long[]> failures = new ConcurrentHashMap<>(); // [windowStartMillis, count]

    public VerificationThrottle(Clock clock) {
        this.clock = clock;
    }

    public void checkAllowed(Long trainerId) {
        long[] f = failures.get(trainerId);
        long now = clock.millis();
        if (f != null && now - f[0] < WINDOW.toMillis() && f[1] >= MAX_FAILURES) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_ATTEMPTS",
                    "Too many failed checks. Wait a few minutes and try again");
        }
    }

    public void recordFailure(Long trainerId) {
        long now = clock.millis();
        failures.compute(trainerId, (k, f) -> {
            if (f == null || now - f[0] >= WINDOW.toMillis()) {
                return new long[] {now, 1};
            }
            f[1]++;
            return f;
        });
        if (failures.size() > 10_000) {
            failures.entrySet().removeIf(e -> now - e.getValue()[0] >= WINDOW.toMillis());
        }
    }
}
