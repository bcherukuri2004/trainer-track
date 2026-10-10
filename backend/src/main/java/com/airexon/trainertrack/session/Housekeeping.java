package com.airexon.trainertrack.session;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.airexon.trainertrack.audit.AuditAction;
import com.airexon.trainertrack.audit.AuditService;
import com.airexon.trainertrack.config.AppProperties;
import com.airexon.trainertrack.verification.VerificationAttemptRepository;

/** Background jobs: close forgotten sessions, and erase old raw GPS coordinates when retention is set. */
@Component
public class Housekeeping {

    private static final Logger log = LoggerFactory.getLogger(Housekeeping.class);

    private final TrainingSessionRepository sessions;
    private final VerificationAttemptRepository verifications;
    private final SessionService sessionService;
    private final Clock clock;
    private final Duration maxDuration;
    private final int retentionDays;
    private final AuditService audit;

    public Housekeeping(TrainingSessionRepository sessions, VerificationAttemptRepository verifications,
            SessionService sessionService, Clock clock, AppProperties props, AuditService audit) {
        this.audit = audit;
        this.sessions = sessions;
        this.verifications = verifications;
        this.sessionService = sessionService;
        this.clock = clock;
        this.maxDuration = props.sessions().maxDuration();
        this.retentionDays = props.retention().locationDays();
        if (maxDuration.isNegative() || maxDuration.isZero()) {
            throw new IllegalStateException("app.sessions.max-duration must be positive");
        }
        if (retentionDays < 0) {
            throw new IllegalStateException("app.retention.location-days must be 0 (off) or positive");
        }
    }

    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT5M")
    public void scheduledAutoClose() {
        closeStaleSessions();
    }

    @Scheduled(initialDelayString = "PT2M", fixedDelayString = "PT6H")
    public void scheduledRetention() {
        eraseOldLocations();
    }

    /** Each session closes in its own transaction, so one failure can't block the rest. */
    public int closeStaleSessions() {
        Instant now = clock.instant();
        Instant cutoff = now.minus(maxDuration);
        int closed = 0;
        for (Long id : sessions.findActiveIdsStartedBefore(cutoff)) {
            try {
                if (sessionService.autoClose(id, maxDuration, now)) {
                    closed++;
                }
            } catch (RuntimeException e) {
                log.warn("Could not auto-close session {}: {}", id, e.toString());
            }
        }
        if (closed > 0) {
            log.info("Auto-closed {} session(s) older than {}", closed, maxDuration);
        }
        return closed;
    }

    /** Returns rows changed; does nothing when retention is off (0 days). */
    @Transactional
    public int eraseOldLocations() {
        if (retentionDays == 0) {
            return 0;
        }
        Instant cutoff = clock.instant().minus(Duration.ofDays(retentionDays));
        int n = sessions.eraseLocationsBefore(cutoff) + verifications.eraseLocationsBefore(cutoff);
        if (n > 0) {
            audit.record(AuditAction.LOCATIONS_ERASED, "SYSTEM", null, "Retention policy",
                    n + " record(s) older than " + retentionDays + " days");
            log.info("Erased GPS coordinates from {} record(s) older than {} days", n, retentionDays);
        }
        return n;
    }
}
