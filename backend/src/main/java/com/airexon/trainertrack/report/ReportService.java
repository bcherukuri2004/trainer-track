package com.airexon.trainertrack.report;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.airexon.trainertrack.branch.Branch;
import com.airexon.trainertrack.branch.BranchRepository;
import com.airexon.trainertrack.common.ApiException;
import com.airexon.trainertrack.common.DateRange;
import com.airexon.trainertrack.config.AppProperties;
import com.airexon.trainertrack.session.SessionStatus;
import com.airexon.trainertrack.session.TrainingSession;
import com.airexon.trainertrack.session.TrainingSessionRepository;
import com.airexon.trainertrack.user.Role;
import com.airexon.trainertrack.user.User;
import com.airexon.trainertrack.user.UserRepository;
import com.airexon.trainertrack.verification.VerificationAttempt;
import com.airexon.trainertrack.verification.VerificationAttemptRepository;

@Service
public class ReportService {

    /** Keeps a single report comfortably in memory. */
    static final long MAX_SOURCE_ROWS = 250_000;

    private final TrainingSessionRepository sessions;
    private final VerificationAttemptRepository verifications;
    private final UserRepository users;
    private final BranchRepository branches;
    private final ZoneId zone;
    private final DateTimeFormatter dateTime;

    public ReportService(TrainingSessionRepository sessions, VerificationAttemptRepository verifications,
            UserRepository users, BranchRepository branches, AppProperties props) {
        this.sessions = sessions;
        this.verifications = verifications;
        this.users = users;
        this.branches = branches;
        this.zone = props.timezone();
        this.dateTime = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(zone);
    }

    @Transactional(readOnly = true)
    public ReportTable build(ReportType type, LocalDate from, LocalDate to) {
        DateRange range = DateRange.of(from, to, zone);
        long rows = sessions.countByStartedAtGreaterThanEqualAndStartedAtLessThan(range.start(), range.end())
                + verifications.countByCreatedAtGreaterThanEqualAndCreatedAtLessThan(range.start(), range.end());
        if (rows > MAX_SOURCE_ROWS) {
            throw ApiException.badRequest("RANGE_TOO_LARGE",
                    "Too much data for one report. Choose a shorter date range");
        }
        return switch (type) {
            case DAILY_SUMMARY -> dailySummary(range, from, to);
            case SESSIONS -> sessionsReport(range, from, to);
            case TRAINER_ACTIVITY -> trainerActivity(range, from, to);
            case BRANCH_ACTIVITY -> branchActivity(range, from, to);
            case VERIFICATIONS -> verificationReport(range, from, to);
        };
    }

    private List<TrainingSession> sessionsIn(DateRange r) {
        return sessions.findByStartedAtGreaterThanEqualAndStartedAtLessThanOrderByStartedAtAsc(r.start(), r.end());
    }

    private List<VerificationAttempt> verificationsIn(DateRange r) {
        return verifications.findByCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtAsc(r.start(), r.end());
    }

    private ReportTable dailySummary(DateRange r, LocalDate from, LocalDate to) {
        Map<LocalDate, long[]> byDay = new TreeMap<>();
        Map<LocalDate, Set<Long>> trainersByDay = new HashMap<>();
        Map<LocalDate, Set<Long>> branchesByDay = new HashMap<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            byDay.put(d, new long[4]); // sessions, completed, flagged, seconds
        }
        for (TrainingSession s : sessionsIn(r)) {
            LocalDate d = s.getStartedAt().atZone(zone).toLocalDate();
            long[] a = byDay.get(d);
            a[0]++;
            if (s.getStatus() == SessionStatus.COMPLETED) {
                a[1]++;
                a[3] += s.getDurationSeconds() == null ? 0 : s.getDurationSeconds();
            }
            if (s.isFlagged()) {
                a[2]++;
            }
            trainersByDay.computeIfAbsent(d, k -> new HashSet<>()).add(s.getTrainer().getId());
            branchesByDay.computeIfAbsent(d, k -> new HashSet<>()).add(s.getBranch().getId());
        }
        Map<LocalDate, long[]> verifByDay = new HashMap<>();
        for (VerificationAttempt v : verificationsIn(r)) {
            long[] a = verifByDay.computeIfAbsent(v.getCreatedAt().atZone(zone).toLocalDate(), k -> new long[2]);
            a[v.isSuccess() ? 0 : 1]++;
        }
        List<List<Object>> rows = new ArrayList<>();
        byDay.forEach((d, a) -> {
            long[] v = verifByDay.getOrDefault(d, new long[2]);
            rows.add(Arrays.asList(d.toString(), a[0], a[1], a[0] - a[1], a[2],
                    trainersByDay.getOrDefault(d, Set.of()).size(), branchesByDay.getOrDefault(d, Set.of()).size(),
                    hours(a[3]), v[0], v[1]));
        });
        return table(ReportType.DAILY_SUMMARY, from, to, List.of("Date", "Sessions", "Completed", "Still active",
                "Flagged", "Trainers", "Branches", "Training hours", "Verifications passed", "Verifications failed"),
                rows);
    }

    private ReportTable sessionsReport(DateRange r, LocalDate from, LocalDate to) {
        List<List<Object>> rows = new ArrayList<>();
        for (TrainingSession s : sessionsIn(r)) {
            rows.add(Arrays.asList(s.getId(), s.getStartedAt().atZone(zone).toLocalDate().toString(),
                    s.getTrainer().getFullName(), s.getTrainer().getEmail(), s.getBranch().getCode(),
                    s.getBranch().getName(), s.getTopic(), fmt(s.getStartedAt()), fmt(s.getEndedAt()),
                    s.getDurationSeconds() == null ? null : minutes(s.getDurationSeconds()), s.getStatus().name(),
                    s.getStartDistanceM(), s.getEndDistanceM(),
                    s.getEndWithinRadius() == null ? null : (s.getEndWithinRadius() ? "Yes" : "No"),
                    s.getEndReason() == null ? null : s.getEndReason().name(), s.isFlagged() ? "Yes" : "No",
                    s.getFlagReason()));
        }
        return table(ReportType.SESSIONS, from, to, List.of("Session ID", "Date", "Trainer", "Trainer email",
                "Branch code", "Branch", "Topic", "Started", "Ended", "Duration (min)", "Status",
                "Start distance (m)", "End distance (m)", "End within radius", "End reason", "Flagged", "Flag reason"),
                rows);
    }

    private ReportTable trainerActivity(DateRange r, LocalDate from, LocalDate to) {
        Map<Long, Agg> agg = new LinkedHashMap<>();
        for (User u : users.findByRoleOrderByFullNameAsc(Role.TRAINER)) {
            agg.put(u.getId(), new Agg(u.getFullName(), u.getEmail(), u.isActive()));
        }
        for (TrainingSession s : sessionsIn(r)) {
            Agg a = agg.get(s.getTrainer().getId());
            if (a != null) {
                a.add(s, s.getBranch().getId());
            }
        }
        for (VerificationAttempt v : verificationsIn(r)) {
            Agg a = agg.get(v.getTrainer().getId());
            if (a != null && !v.isSuccess()) {
                a.failedVerifications++;
            }
        }
        List<List<Object>> rows = agg.values().stream()
                .map(a -> Arrays.<Object>asList(a.name, a.secondary, a.active ? "Active" : "Inactive", a.sessions,
                        a.completed, a.flagged, hours(a.seconds), a.others.size(), a.failedVerifications,
                        fmt(a.lastSession)))
                .toList();
        return table(ReportType.TRAINER_ACTIVITY, from, to, List.of("Trainer", "Email", "Account", "Sessions",
                "Completed", "Flagged", "Training hours", "Branches visited", "Failed verifications", "Last session"),
                rows);
    }

    private ReportTable branchActivity(DateRange r, LocalDate from, LocalDate to) {
        Map<Long, Agg> agg = new LinkedHashMap<>();
        for (Branch b : branches.findAll().stream().sorted(Comparator.comparing(Branch::getName)).toList()) {
            agg.put(b.getId(), new Agg(b.getName(), b.getCode(), b.isActive()));
        }
        for (TrainingSession s : sessionsIn(r)) {
            Agg a = agg.get(s.getBranch().getId());
            if (a != null) {
                a.add(s, s.getTrainer().getId());
            }
        }
        for (VerificationAttempt v : verificationsIn(r)) {
            Agg a = v.getBranch() == null ? null : agg.get(v.getBranch().getId());
            if (a != null && !v.isSuccess()) {
                a.failedVerifications++;
            }
        }
        List<List<Object>> rows = agg.values().stream()
                .map(a -> Arrays.<Object>asList(a.name, a.secondary, a.active ? "Active" : "Inactive", a.sessions,
                        a.completed, a.flagged, hours(a.seconds), a.others.size(), a.failedVerifications,
                        fmt(a.lastSession)))
                .toList();
        return table(ReportType.BRANCH_ACTIVITY, from, to, List.of("Branch", "Code", "Status", "Sessions",
                "Completed", "Flagged", "Training hours", "Distinct trainers", "Failed verifications", "Last session"),
                rows);
    }

    private ReportTable verificationReport(DateRange r, LocalDate from, LocalDate to) {
        List<List<Object>> rows = new ArrayList<>();
        for (VerificationAttempt v : verificationsIn(r)) {
            rows.add(Arrays.asList(v.getId(), fmt(v.getCreatedAt()), v.getTrainer().getFullName(),
                    v.getBranch() == null ? null : v.getBranch().getName(), v.getType().name(),
                    v.isSuccess() ? "Passed" : "Failed",
                    v.getFailureReason() == null ? null : v.getFailureReason().name(), v.getDistanceM(),
                    v.getAccuracyM(), v.getLatitude(), v.getLongitude(),
                    v.getSession() == null ? null : v.getSession().getId()));
        }
        return table(ReportType.VERIFICATIONS, from, to, List.of("ID", "Time", "Trainer", "Branch", "Type",
                "Result", "Failure reason", "Distance (m)", "Accuracy (m)", "Latitude", "Longitude", "Session ID"),
                rows);
    }

    private ReportTable table(ReportType type, LocalDate from, LocalDate to, List<String> headers,
            List<List<Object>> rows) {
        return new ReportTable(type.title(), from.toString(), to.toString(), headers, rows);
    }

    private String fmt(Instant i) {
        return i == null ? null : dateTime.format(i);
    }

    private static double hours(long seconds) {
        return Math.round(seconds / 36.0) / 100.0;
    }

    private static double minutes(long seconds) {
        return Math.round(seconds / 0.6) / 100.0;
    }

    private static final class Agg {
        final String name;
        final String secondary;
        final boolean active;
        long sessions;
        long completed;
        long flagged;
        long seconds;
        long failedVerifications;
        Instant lastSession;
        final Set<Long> others = new HashSet<>();

        Agg(String name, String secondary, boolean active) {
            this.name = name;
            this.secondary = secondary;
            this.active = active;
        }

        void add(TrainingSession s, Long otherId) {
            sessions++;
            if (s.getStatus() == SessionStatus.COMPLETED) {
                completed++;
                seconds += s.getDurationSeconds() == null ? 0 : s.getDurationSeconds();
            }
            if (s.isFlagged()) {
                flagged++;
            }
            others.add(otherId);
            if (lastSession == null || s.getStartedAt().isAfter(lastSession)) {
                lastSession = s.getStartedAt();
            }
        }
    }
}
