package com.airexon.trainertrack.session;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.airexon.trainertrack.assignment.AssignmentService;
import com.airexon.trainertrack.face.FaceTemplateRepository;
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
import com.airexon.trainertrack.session.ReviewStatus;
import com.airexon.trainertrack.user.User;
import com.airexon.trainertrack.user.UserRepository;
import com.airexon.trainertrack.verification.Geo;
import com.airexon.trainertrack.verification.VerificationAttempt;
import com.airexon.trainertrack.verification.VerificationFailure;
import com.airexon.trainertrack.verification.VerificationService;
import com.airexon.trainertrack.verification.VerificationType;
import com.airexon.trainertrack.verification.dto.VerificationDtos.GpsResult;

@Service
public class SessionService {

    private final TrainingSessionRepository sessions;
    private final UserRepository users;
    private final BranchRepository branches;
    private final VerificationService verification;
    private final AuditService audit;
    private final AssignmentService assignments;
    private final FaceTemplateRepository faces;
    private final Clock clock;
    private final ZoneId zone;

    private final boolean faceRequired;

    public SessionService(TrainingSessionRepository sessions, UserRepository users, BranchRepository branches,
            VerificationService verification, Clock clock, AppProperties props, AuditService audit, AssignmentService assignments,
            FaceTemplateRepository faces, @Value("${app.face.required:true}") boolean faceRequired) {
        this.faceRequired = faceRequired;
        this.faces = faces;
        this.assignments = assignments;
        this.audit = audit;
        this.sessions = sessions;
        this.users = users;
        this.branches = branches;
        this.verification = verification;
        this.clock = clock;
        this.zone = props.timezone();
    }

    /**
     * Starts a clock record using the nearest active location. Location problems are recorded for
     * administrator review, but do not prevent clocking in.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public SessionResponse start(Long trainerId, StartSessionRequest req) {
        return start(trainerId, req, null);
    }

    /** faceDistance: the face match at clock-in, or null when clocking in without the face check. */
    @Transactional(noRollbackFor = ApiException.class)
    public SessionResponse start(Long trainerId, StartSessionRequest req, Double faceDistance) {
        User trainer = users.findByIdForUpdate(trainerId).orElseThrow(() -> ApiException.notFound("Trainer"));
        if (!trainer.isActive()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_DISABLED", "Your account is deactivated");
        }
        if (sessions.findFirstByTrainerIdAndStatus(trainerId, SessionStatus.ACTIVE).isPresent()) {
            throw ApiException.conflict("SESSION_ALREADY_ACTIVE", "You already have an active session. End it first");
        }
        if (faceRequired && faceDistance == null) {
            throw ApiException.conflict("FACE_REQUIRED", "Scan your face to clock in. Set it up under Account first");
        }
        List<Branch> candidates = branches.findByActiveTrueOrderByNameAsc();
        if (candidates.isEmpty()) {
            throw ApiException.conflict("NO_ACTIVE_LOCATIONS", "No active locations are configured. Ask an administrator");
        }
        // Prefer a branch the trainer is scheduled at today when they are inside its area, so two branches close
        // together can't steal an on-plan clock-in; otherwise the nearest configured branch.
        List<Long> scheduled = assignments.scheduledBranchIdsToday(trainerId);
        Branch branch = candidates.stream()
                .filter(b -> scheduled.contains(b.getId()) && Geo.distanceMeters(req.latitude(), req.longitude(),
                        b.getLatitude(), b.getLongitude()) <= b.getRadiusMeters())
                .findFirst()
                .orElseGet(() -> candidates.stream()
                        .min(java.util.Comparator.comparingDouble(b -> Geo.distanceMeters(req.latitude(),
                                req.longitude(), b.getLatitude(), b.getLongitude())))
                        .orElseThrow());

        GpsResult gps = verification.checkGps(branch, req.latitude(), req.longitude(), req.accuracy());
        VerificationAttempt gpsAttempt = verification.recordGps(trainer, branch, VerificationType.GPS,
                req.latitude(), req.longitude(), req.accuracy(), gps);

        TrainingSession s = sessions.save(new TrainingSession(trainer, branch, null, clock.instant(),
                req.latitude(), req.longitude(), req.accuracy(), gps.distanceMeters()));
        gpsAttempt.attachTo(s);
        if (!gps.success()) {
            s.flag("Clock-in location needs review: " + gps.failureReason());
        }
        markFace(s, trainerId, true, faceDistance);
        List<String> scheduledElsewhere = assignments.fulfil(trainer, branch, s);
        if (!scheduledElsewhere.isEmpty()) {
            s.flag("Not the scheduled branch (scheduled today: " + String.join(", ", scheduledElsewhere) + ")");
        }
        return SessionMapper.toResponse(s);
    }

    /** Ends the trainer's own session with a final GPS check. A failed or missing check flags the session. */
    @Transactional
    public EndSessionResponse end(Long trainerId, Long sessionId, EndSessionRequest req) {
        return end(trainerId, sessionId, req, null);
    }

    @Transactional
    public EndSessionResponse end(Long trainerId, Long sessionId, EndSessionRequest req, Double faceDistance) {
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
        Boolean withinRadius = null;
        if (check.success()) {
            withinRadius = true;
        } else if (check.failureReason() == VerificationFailure.OUT_OF_RANGE) {
            withinRadius = false;
        }
        s.complete(clock.instant(), EndReason.TRAINER_ENDED, attempt.getLatitude(), attempt.getLongitude(), acc,
                distance, withinRadius);
        if (!check.success()) {
            s.flag("Final GPS check failed: " + check.failureReason());
        }
        markFace(s, trainerId, false, faceDistance);
        return new EndSessionResponse(SessionMapper.toResponse(s), check);
    }

    @Transactional
    public SessionResponse review(Long sessionId, ReviewStatus status, String reason) {
        TrainingSession s = sessions.findWithDetailsByIdForUpdate(sessionId)
                .orElseThrow(() -> ApiException.notFound("Session"));
        if (s.getStatus() != SessionStatus.COMPLETED) {
            throw ApiException.conflict("SESSION_STILL_ACTIVE", "A clock record can be reviewed after clock-out");
        }
        String note = reason == null || reason.isBlank() ? null : reason.trim();
        if (status == ReviewStatus.FLAGGED && note == null) {
            throw ApiException.badRequest("REVIEW_REASON_REQUIRED", "A reason is required when flagging a clock record");
        }
        String before = s.getReviewStatus() + (s.getReviewNote() == null ? "" : ": " + s.getReviewNote());
        String after = status + (note == null ? "" : ": " + note);
        if (s.getReviewStatus() != status || !java.util.Objects.equals(s.getReviewNote(), note)) {
            s.review(status, note);
            audit.record(AuditAction.SESSION_REVIEW_UPDATED, "SESSION", s.getId(),
                    s.getTrainer().getFullName() + " at " + s.getBranch().getName(), before + " → " + after);
        }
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


    /** Records the face match, or flags a trainer who set up face clock-in but skipped it. */
    private void markFace(TrainingSession s, Long trainerId, boolean atStart, Double faceDistance) {
        if (faceDistance != null) {
            s.recordFace(atStart, faceDistance);
        } else if (faces.existsById(trainerId)) {
            s.flag(atStart ? "Clocked in without the face check" : "Clocked out without the face check");
        }
    }
}
