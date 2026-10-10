package com.airexon.trainertrack.dashboard;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.airexon.trainertrack.branch.BranchRepository;
import com.airexon.trainertrack.config.AppProperties;
import com.airexon.trainertrack.session.SessionMapper;
import com.airexon.trainertrack.session.SessionStatus;
import com.airexon.trainertrack.session.TrainingSession;
import com.airexon.trainertrack.session.TrainingSessionRepository;
import com.airexon.trainertrack.session.dto.SessionDtos.SessionResponse;
import com.airexon.trainertrack.user.Role;
import com.airexon.trainertrack.user.UserRepository;
import com.airexon.trainertrack.verification.VerificationAdminController;
import com.airexon.trainertrack.verification.VerificationAttemptRepository;
import com.airexon.trainertrack.verification.dto.VerificationDtos.VerificationAttemptResponse;

@RestController
@RequestMapping("/api/admin/dashboard")
public class AdminDashboardController {

    public record Counts(long total, long active) {
    }

    public record Today(long sessionsStarted, long sessionsCompleted, long flaggedSessions,
            long completedSeconds, long verificationsPassed, long verificationsFailed) {
    }

    public record AdminDashboardResponse(Counts trainers, Counts branches, long totalCompletedSessions, Today today,
            List<SessionResponse> activeSessions, List<SessionResponse> recentSessions,
            List<VerificationAttemptResponse> recentVerifications) {
    }

    private final UserRepository users;
    private final BranchRepository branches;
    private final TrainingSessionRepository sessions;
    private final VerificationAttemptRepository verifications;
    private final Clock clock;
    private final AppProperties props;

    public AdminDashboardController(UserRepository users, BranchRepository branches,
            TrainingSessionRepository sessions, VerificationAttemptRepository verifications, Clock clock,
            AppProperties props) {
        this.users = users;
        this.branches = branches;
        this.sessions = sessions;
        this.verifications = verifications;
        this.clock = clock;
        this.props = props;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public AdminDashboardResponse dashboard() {
        Instant startOfDay = LocalDate.now(clock.withZone(props.timezone())).atStartOfDay(props.timezone()).toInstant();
        List<TrainingSession> todays = sessions
                .findByStartedAtGreaterThanEqualAndStartedAtLessThanOrderByStartedAtAsc(startOfDay, clock.instant().plusSeconds(1));
        long completedSeconds = todays.stream().filter(s -> s.getDurationSeconds() != null)
                .mapToLong(TrainingSession::getDurationSeconds).sum();
        Today today = new Today(todays.size(),
                sessions.countByStatusAndEndedAtGreaterThanEqual(SessionStatus.COMPLETED, startOfDay),
                sessions.countByFlaggedTrueAndStartedAtGreaterThanEqual(startOfDay), completedSeconds,
                verifications.countBySuccessTrueAndCreatedAtGreaterThanEqual(startOfDay),
                verifications.countBySuccessFalseAndCreatedAtGreaterThanEqual(startOfDay));
        return new AdminDashboardResponse(
                new Counts(users.countByRole(Role.TRAINER), users.countByRoleAndActiveTrue(Role.TRAINER)),
                new Counts(branches.count(), branches.countByActiveTrue()),
                sessions.countByStatus(SessionStatus.COMPLETED),
                today,
                sessions.findByStatusOrderByStartedAtDesc(SessionStatus.ACTIVE).stream().map(SessionMapper::toResponse)
                        .toList(),
                sessions.findTop10ByOrderByStartedAtDesc().stream().map(SessionMapper::toResponse).toList(),
                verifications.findTop10ByOrderByCreatedAtDesc().stream().map(VerificationAdminController::toResponse)
                        .toList());
    }
}
