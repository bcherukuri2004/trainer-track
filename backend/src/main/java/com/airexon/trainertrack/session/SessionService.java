package com.airexon.trainertrack.session;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.airexon.trainertrack.audit.AuditAction;
import com.airexon.trainertrack.audit.AuditService;
import com.airexon.trainertrack.branch.Branch;
import com.airexon.trainertrack.branch.BranchRepository;
import com.airexon.trainertrack.common.ApiException;
import com.airexon.trainertrack.common.DateRange;
import com.airexon.trainertrack.common.PageResponse;
import com.airexon.trainertrack.common.Pages;
import com.airexon.trainertrack.config.AppProperties;
import com.airexon.trainertrack.session.dto.SessionDtos.EndSessionRequest;
import com.airexon.trainertrack.session.dto.SessionDtos.EndSessionResponse;
import com.airexon.trainertrack.session.dto.SessionDtos.SessionResponse;
import com.airexon.trainertrack.session.dto.SessionDtos.StartSessionRequest;
import com.airexon.trainertrack.session.dto.SessionDtos.TrainerDashboardResponse;
import com.airexon.trainertrack.user.User;
import com.airexon.trainertrack.user.UserRepository;
import com.airexon.trainertrack.verification.VerificationAttempt;
import com.airexon.trainertrack.verification.VerificationFailure;
import com.airexon.trainertrack.verification.VerificationService;
import com.airexon.trainertrack.verification.VerificationThrottle;
import com.airexon.trainertrack.verification.VerificationType;
import com.airexon.trainertrack.verification.dto.VerificationDtos.GpsCheckRequest;
import com.airexon.trainertrack.verification.dto.VerificationDtos.GpsResult;
import com.airexon.trainertrack.verification.dto.VerificationDtos.QrCheckRequest;
import com.airexon.trainertrack.verification.dto.VerificationDtos.QrResult;

@Service
public class SessionService {

    private final TrainingSessionRepository sessions;
    private final UserRepository users;
    private final BranchRepository branches;
    private final VerificationService verification;
    private final VerificationThrottle throttle;
    private final AuditService audit;
    private final Clock clock;
    private final ZoneId zone;

    public SessionService(TrainingSessionRepository sessions, UserRepository users, BranchRepository branches,
            VerificationService verification, VerificationThrottle throttle, Clock clock, AppProperties props,
            AuditService audit) {
        this.audit = audit;
        this.sessions = sessions;
        this.users = users;
        this.branches = branches;
        this.verification = verification;
        this.throttle = throttle;
        this.clock = clock;
        this.zone = props.timezone();
    }

    /** Step-by-step GPS check for the trainer UI. Only failures are logged; the start logs the success. */
    @Transactional
    public GpsResult previewGps(Long trainerId, GpsCheckRequest req) {
        throttle.checkAllowed(trainerId);
        Branch branch = findBranch(req.branchId());
        GpsResult r = verification.checkGps(branch, req.latitude(), req.longitude(), req.accuracy());
        if (!r.success()) {
            throttle.recordFailure(trainerId);
            verification.recordGps(trainer(trainerId), branch, VerificationType.GPS, req.latitude(), req.longitude(),
                    req.accuracy(), r);
        }
        return r;
    }

    @Transactional
    public QrResult previewQr(Long trainerId, QrCheckRequest req) {
        throttle.checkAllowed(trainerId);
        Branch branch = findBranch(req.branchId());
        QrResult r = verification.checkQr(branch, req.qrPayload());
        if (!r.success()) {
            throttle.recordFailure(trainerId);
            verification.recordQr(trainer(trainerId), branch, r);
        }
        return r;
    }

    /**
     * Starts a session after re-checking GPS and QR on the server (the client's earlier checks are not
     * trusted). Failed attempts are kept even though the request fails.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public SessionResponse start(Long trainerId, StartSessionRequest req) {
        User trainer = users.findByIdForUpdate(trainerId).orElseThrow(() -> ApiException.notFound("Trainer"));
        if (!trainer.isActive()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_DISABLED", "Your account is deactivated");
        }
        throttle.checkAllowed(trainerId);
        if (sessions.findFirstByTrainerIdAndStatus(trainerId, SessionStatus.ACTIVE).isPresent()) {
            throw ApiException.conflict("SESSION_ALREADY_ACTIVE", "You already have an active session. End it first");
        }
        Branch branch = findBranch(req.branchId());

        GpsResult gps = verification.checkGps(branch, req.latitude(), req.longitude(), req.accuracy());
        VerificationAttempt gpsAttempt = verification.recordGps(trainer, branch, VerificationType.GPS,
                req.latitude(), req.longitude(), req.accuracy(), gps);
        if (!gps.success()) {
            throttle.recordFailure(trainerId);
            throw verificationFailed(gps.failureReason());
        }
        QrResult qr = verification.checkQr(branch, req.qrPayload());
        VerificationAttempt qrAttempt = verification.recordQr(trainer, branch, qr);
        if (!qr.success()) {
            throttle.recordFailure(trainerId);
            throw verificationFailed(qr.failureReason());
        }

        String topic = req.topic() == null || req.topic().isBlank() ? null : req.topic().trim();
        TrainingSession s = sessions.save(new TrainingSession(trainer, branch, topic, clock.instant(),
                req.latitude(), req.longitude(), req.accuracy(), gps.distanceMeters()));
        gpsAttempt.attachTo(s);
        qrAttempt.attachTo(s);
        return SessionMapper.toResponse(s);
    }

    /** Ends the trainer's own session with a final GPS check. A failed or missing check flags the session. */
    @Transactional
    public EndSessionResponse end(Long trainerId, Long sessionId, EndSessionRequest req) {
        User trainer = users.findByIdForUpdate(trainerId).orElseThrow(() -> ApiException.notFound("Trainer"));
        TrainingSession s = sessions.findWithDetailsByIdForUpdate(sessionId)
                .filter(x -> x.getTrainer().getId().equals(trainerId))
                .orElseThrow(() -> ApiException.notFound("Session"));
        if (s.getStatus() != SessionStatus.ACTIVE) {
            throw ApiException.conflict("SESSION_NOT_ACTIVE", "This session has already ended");
        }
        Double lat = req == null ? null : req.latitude();
        Double lng = req == null ? null : req.longitude();
        Double acc = req == null ? null : req.accuracy();
        Branch branch = s.getBranch();

        GpsResult check = verification.checkLocation(branch, lat, lng, acc);
        VerificationAttempt attempt = verification.recordGps(trainer, branch, VerificationType.END_GPS, lat, lng, acc,
                check);
        attempt.attachTo(s);

        Double distance = check.distanceMeters() < 0 ? null : check.distanceMeters();
        s.complete(clock.instant(), EndReason.TRAINER_ENDED, attempt.getLatitude(), attempt.getLongitude(), acc,
                distance, check.success());
        if (!check.success()) {
            s.flag("Final GPS check failed: " + check.failureReason());
        }
        return new EndSessionResponse(SessionMapper.toResponse(s), check);
    }

    @Transactional
    public SessionResponse adminClose(Long sessionId, String reason) {
        // Take the same per-trainer lock as start/end before reading the session, so they serialise.
        Long trainerId = sessions.findTrainerIdById(sessionId).orElseThrow(() -> ApiException.notFound("Session"));
        users.findByIdForUpdate(trainerId);
        // Locking read: on MySQL a plain read here could return the snapshot from before we waited for the lock.
        TrainingSession s = sessions.findWithDetailsByIdForUpdate(sessionId)
                .orElseThrow(() -> ApiException.notFound("Session"));
        if (s.getStatus() != SessionStatus.ACTIVE) {
            throw ApiException.conflict("SESSION_NOT_ACTIVE", "This session has already ended");
        }
        s.complete(clock.instant(), EndReason.ADMIN_CLOSED, null, null, null, null, null);
        s.flag("Closed by administrator" + (reason == null || reason.isBlank() ? "" : ": " + reason.trim()));
        audit.record(AuditAction.SESSION_CLOSED_BY_ADMIN, "SESSION", s.getId(),
                s.getTrainer().getFullName() + " at " + s.getBranch().getName(),
                reason == null || reason.isBlank() ? null : reason.trim());
        return SessionMapper.toResponse(s);
    }

    /**
     * Closes one session that ran past the maximum duration. Returns false if it was already ended.
     * Takes the trainer row lock like start/end/admin close, so it can't race them.
     */
    @Transactional
    public boolean autoClose(Long sessionId, java.time.Duration maxDuration, Instant now) {
        Long trainerId = sessions.findTrainerIdById(sessionId).orElse(null);
        if (trainerId == null) {
            return false;
        }
        users.findByIdForUpdate(trainerId);
        TrainingSession s = sessions.findWithDetailsByIdForUpdate(sessionId).orElse(null);
        if (s == null || s.getStatus() != SessionStatus.ACTIVE) {
            return false;
        }
        // End at the limit, not "now", so a forgotten session doesn't inflate training hours.
        Instant endAt = s.getStartedAt().plus(maxDuration);
        s.complete(endAt.isAfter(now) ? now : endAt, EndReason.AUTO_CLOSED, null, null, null, null, null);
        s.flag("Closed automatically after " + maxDuration.toHours() + " h without being ended");
        audit.record(AuditAction.SESSION_AUTO_CLOSED, "SESSION", s.getId(),
                s.getTrainer().getFullName() + " at " + s.getBranch().getName(), "Limit " + maxDuration.toHours() + " h");
        return true;
    }

    @Transactional(readOnly = true)
    public Optional<SessionResponse> active(Long trainerId) {
        return sessions.findFirstByTrainerIdAndStatus(trainerId, SessionStatus.ACTIVE).map(SessionMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public SessionResponse get(Long sessionId) {
        return sessions.findWithDetailsById(sessionId).map(SessionMapper::toResponse)
                .orElseThrow(() -> ApiException.notFound("Session"));
    }

    @Transactional(readOnly = true)
    public PageResponse<SessionResponse> search(Long trainerId, Long branchId, SessionStatus status, Boolean flagged,
            LocalDate from, LocalDate to, Integer page, Integer size) {
        DateRange range = DateRange.optional(from, to, zone);
        return PageResponse.of(
                sessions.findAll(SessionFilters.of(trainerId, branchId, status, flagged, range.start(), range.end()),
                        Pages.of(page, size, Sort.by(Sort.Direction.DESC, "startedAt"))),
                SessionMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public List<SessionResponse> activeSessions() {
        return sessions.findByStatusOrderByStartedAtDesc(SessionStatus.ACTIVE).stream()
                .map(SessionMapper::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public TrainerDashboardResponse trainerDashboard(Long trainerId) {
        LocalDate today = LocalDate.now(clock.withZone(zone));
        Instant startOfDay = today.atStartOfDay(zone).toInstant();
        Instant startOfWeek = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay(zone)
                .toInstant();
        Instant startOfMonth = today.withDayOfMonth(1).atStartOfDay(zone).toInstant();
        return new TrainerDashboardResponse(
                active(trainerId).orElse(null),
                sessions.countByTrainerIdAndStartedAtGreaterThanEqual(trainerId, startOfDay),
                sessions.sumCompletedSecondsForTrainerSince(trainerId, startOfWeek),
                sessions.countByTrainerIdAndStartedAtGreaterThanEqual(trainerId, startOfMonth),
                sessions.findByTrainerIdOrderByStartedAtDesc(trainerId, Pages.of(0, 5, Sort.unsorted())).stream()
                        .map(SessionMapper::toResponse).toList());
    }

    private Branch findBranch(Long id) {
        return branches.findById(id).orElseThrow(() -> ApiException.notFound("Branch"));
    }

    private User trainer(Long id) {
        return users.findById(id).orElseThrow(() -> ApiException.notFound("Trainer"));
    }

    private static ApiException verificationFailed(VerificationFailure f) {
        return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, f.name(), f.message());
    }
}
