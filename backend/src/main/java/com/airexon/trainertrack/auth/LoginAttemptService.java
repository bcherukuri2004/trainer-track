package com.airexon.trainertrack.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;

import com.airexon.trainertrack.config.AppProperties;

/**
 * Locks an email out for a while after too many failed logins, to slow down password guessing.
 * In-memory: fine for the single-instance deployment this project targets.
 */
@Service
public class LoginAttemptService {

    private final int maxFailures;
    private final Duration lockout;
    private final Clock clock;
    private final ConcurrentHashMap<String, Attempts> attempts = new ConcurrentHashMap<>();

    public LoginAttemptService(AppProperties props, Clock clock) {
        this.maxFailures = props.security().maxFailedLogins();
        this.lockout = props.security().lockoutDuration();
        this.clock = clock;
    }

    public boolean isLocked(String email) {
        Attempts a = attempts.get(key(email));
        return a != null && a.lockedUntil != null && clock.instant().isBefore(a.lockedUntil);
    }

    public void recordFailure(String email) {
        Instant now = clock.instant();
        attempts.compute(key(email), (k, a) -> {
            if (a == null || (a.lockedUntil != null && !now.isBefore(a.lockedUntil))
                    || now.isAfter(a.firstFailure.plus(lockout))) {
                a = new Attempts(now);
            }
            a.count++;
            if (a.count >= maxFailures) {
                a.lockedUntil = now.plus(lockout);
            }
            return a;
        });
        if (attempts.size() > 10_000) {
            attempts.entrySet().removeIf(e -> now.isAfter(e.getValue().firstFailure.plus(lockout.multipliedBy(2))));
        }
    }

    public void recordSuccess(String email) {
        attempts.remove(key(email));
    }

    private static String key(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private static final class Attempts {
        final Instant firstFailure;
        int count;
        Instant lockedUntil;

        Attempts(Instant firstFailure) {
            this.firstFailure = firstFailure;
        }
    }
}
