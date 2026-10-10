package com.airexon.trainertrack.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;

import com.airexon.trainertrack.config.AppProperties;

/**
 * Throttles password guessing. Each attempt is counted <em>before</em> the password is checked, so a burst
 * of parallel requests cannot slip past the limit, and a success clears the account's counter.
 * Keys are per account (or per typed email for unknown accounts) and, with a higher limit, per IP address.
 * In-memory: fine for the single-instance deployment this project targets.
 */
@Service
public class LoginAttemptService {

    /** An IP can make this many times more failed attempts than one account: offices share one IP. */
    static final int IP_MULTIPLIER = 10;

    private final int maxPerAccount;
    private final Duration window;
    private final Clock clock;
    private final ConcurrentHashMap<String, Counter> counters = new ConcurrentHashMap<>();

    public LoginAttemptService(AppProperties props, Clock clock) {
        this.maxPerAccount = props.security().maxFailedLogins();
        this.window = props.security().lockoutDuration();
        this.clock = clock;
    }

    /**
     * Counts one attempt for the account up front (so parallel guesses can't race past the limit).
     * Returns false, counting nothing, if the account or the IP is already over its limit.
     */
    public boolean tryAcquire(String accountKey, String ip) {
        Instant now = clock.instant();
        if (isOver(ipKey(ip), maxPerAccount * IP_MULTIPLIER, now)) {
            return false;
        }
        // Check and count in one atomic step on the map entry, so parallel requests can't both slip in.
        boolean[] granted = {false};
        counters.compute(accountKey, (k, c) -> {
            if (c == null || expired(c, now)) {
                c = new Counter(now);
            }
            if (c.count < maxPerAccount) {
                c.count++;
                granted[0] = true;
            }
            return c;
        });
        prune(now);
        return granted[0];
    }

    /** A wrong password: counts against the IP too, so spraying many accounts from one address is capped. */
    public void recordFailure(String ip) {
        increment(ipKey(ip), clock.instant());
    }

    /** Successful login clears the account's counter. The IP's failures stay. */
    public void recordSuccess(String accountKey) {
        counters.remove(accountKey);
    }

    /** Clears all counters. Used by tests so throttling state doesn't leak between them. */
    public void clear() {
        counters.clear();
    }

    private static String ipKey(String ip) {
        return "ip:" + (ip == null ? "" : ip);
    }

    public boolean isLocked(String accountKey) {
        return isOver(accountKey, maxPerAccount, clock.instant());
    }

    private boolean isOver(String key, int max, Instant now) {
        Counter c = counters.get(key);
        return c != null && !expired(c, now) && c.count >= max;
    }

    private void increment(String key, Instant now) {
        counters.compute(key, (k, c) -> {
            if (c == null || expired(c, now)) {
                c = new Counter(now);
            }
            c.count++;
            return c;
        });
    }

    private boolean expired(Counter c, Instant now) {
        return !now.isBefore(c.windowStart.plus(window));
    }

    private void prune(Instant now) {
        if (counters.size() > 10_000) {
            counters.entrySet().removeIf(e -> expired(e.getValue(), now));
        }
    }

    private static final class Counter {
        final Instant windowStart;
        int count;

        Counter(Instant windowStart) {
            this.windowStart = windowStart;
        }
    }
}
