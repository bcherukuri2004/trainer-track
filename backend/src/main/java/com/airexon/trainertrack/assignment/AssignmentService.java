package com.airexon.trainertrack.assignment;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.airexon.trainertrack.assignment.AssignmentDtos.AssignmentRequest;
import com.airexon.trainertrack.assignment.AssignmentDtos.AssignmentResponse;
import com.airexon.trainertrack.assignment.AssignmentDtos.AssignmentStatus;
import com.airexon.trainertrack.audit.AuditAction;
import com.airexon.trainertrack.audit.AuditService;
import com.airexon.trainertrack.audit.AuditService.Diff;
import com.airexon.trainertrack.auth.AuthUser;
import com.airexon.trainertrack.branch.Branch;
import com.airexon.trainertrack.branch.BranchRepository;
import com.airexon.trainertrack.common.ApiException;
import com.airexon.trainertrack.common.PageResponse;
import com.airexon.trainertrack.common.Pages;
import com.airexon.trainertrack.config.AppProperties;
import com.airexon.trainertrack.session.TrainingSession;
import com.airexon.trainertrack.user.Role;
import com.airexon.trainertrack.user.User;
import com.airexon.trainertrack.user.UserRepository;

import jakarta.persistence.criteria.Predicate;

@Service
public class AssignmentService {

    /** How far ahead an assignment may be scheduled. */
    static final int MAX_DAYS_AHEAD = 366;
    /** How many days of upcoming assignments a trainer sees. */
    static final int TRAINER_LOOKAHEAD_DAYS = 14;

    private final AssignmentRepository assignments;
    private final UserRepository users;
    private final BranchRepository branches;
    private final AuditService audit;
    private final Clock clock;
    private final ZoneId zone;

    public AssignmentService(AssignmentRepository assignments, UserRepository users, BranchRepository branches,
            AuditService audit, Clock clock, AppProperties props) {
        this.assignments = assignments;
        this.users = users;
        this.branches = branches;
        this.audit = audit;
        this.clock = clock;
        this.zone = props.timezone();
    }

    LocalDate today() {
        return LocalDate.now(clock.withZone(zone));
    }

    @Transactional(readOnly = true)
    public PageResponse<AssignmentResponse> search(Long trainerId, Long branchId, LocalDate from, LocalDate to,
            Integer page, Integer size) {
        if (from != null && to != null && to.isBefore(from)) {
            throw ApiException.badRequest("INVALID_DATE_RANGE", "'to' must not be before 'from'");
        }
        Specification<Assignment> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (trainerId != null) {
                p.add(cb.equal(root.get("trainer").get("id"), trainerId));
            }
            if (branchId != null) {
                p.add(cb.equal(root.get("branch").get("id"), branchId));
            }
            if (from != null) {
                p.add(cb.greaterThanOrEqualTo(root.get("date"), from));
            }
            if (to != null) {
                p.add(cb.lessThanOrEqualTo(root.get("date"), to));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
        LocalDate today = today();
        return PageResponse.of(assignments.findAll(spec, Pages.of(page, size,
                Sort.by("date").ascending().and(Sort.by("startTime").ascending()).and(Sort.by("id")))),
                a -> toResponse(a, today));
    }

    /** The trainer's own plan: today plus the next two weeks. */
    @Transactional(readOnly = true)
    public List<AssignmentResponse> upcomingFor(Long trainerId) {
        LocalDate today = today();
        return assignments.findByTrainerIdAndDateBetweenOrderByDateAscStartTimeAscIdAsc(trainerId, today,
                today.plusDays(TRAINER_LOOKAHEAD_DAYS)).stream().map(a -> toResponse(a, today)).toList();
    }

    @Transactional
    public AssignmentResponse create(AssignmentRequest req) {
        User trainer = activeTrainer(req.trainerId());
        Branch branch = activeBranch(req.branchId());
        checkDate(req.date());
        Assignment a = assignments.save(new Assignment(trainer, branch, req.date(), req.startTime(), clean(req.topic()),
                clean(req.notes()), currentUserId()));
        audit.record(AuditAction.ASSIGNMENT_CREATED, "ASSIGNMENT", a.getId(), label(a), null);
        return toResponse(a, today());
    }

    @Transactional
    public AssignmentResponse update(Long id, AssignmentRequest req) {
        Assignment a = find(id);
        if (a.isFulfilled()) {
            throw ApiException.conflict("ASSIGNMENT_DONE", "The trainer already clocked in for this assignment");
        }
        User trainer = a.getTrainer().getId().equals(req.trainerId()) ? a.getTrainer() : activeTrainer(req.trainerId());
        Branch branch = a.getBranch().getId().equals(req.branchId()) ? a.getBranch() : activeBranch(req.branchId());
        checkDate(req.date());
        Diff diff = new Diff().field("trainer", a.getTrainer().getFullName(), trainer.getFullName())
                .field("branch", a.getBranch().getName(), branch.getName()).field("date", a.getDate(), req.date())
                .field("time", a.getStartTime(), req.startTime()).field("topic", a.getTopic(), clean(req.topic()))
                .field("notes", a.getNotes(), clean(req.notes()));
        a.reschedule(trainer, branch, req.date(), req.startTime(), clean(req.topic()), clean(req.notes()));
        if (!diff.isEmpty()) {
            audit.record(AuditAction.ASSIGNMENT_UPDATED, "ASSIGNMENT", a.getId(), label(a), diff.toString());
        }
        return toResponse(a, today());
    }

    @Transactional
    public void cancel(Long id) {
        Assignment a = find(id);
        if (a.isFulfilled()) {
            throw ApiException.conflict("ASSIGNMENT_DONE", "The trainer already clocked in for this assignment");
        }
        audit.record(AuditAction.ASSIGNMENT_CANCELLED, "ASSIGNMENT", a.getId(), label(a), null);
        assignments.delete(a);
    }

    /**
     * Called inside the clock-in transaction. Links the session to an open assignment for this trainer,
     * branch and day, and returns the branches they WERE scheduled at today when none matched (empty = on plan,
     * or nothing scheduled, which is never flagged).
     */
    @Transactional
    public List<String> fulfil(User trainer, Branch branch, TrainingSession session) {
        List<Assignment> todays = assignments.findByTrainerIdAndDateOrderByStartTimeAscIdAsc(trainer.getId(), today());
        for (Assignment a : todays) {
            if (!a.isFulfilled() && a.getBranch().getId().equals(branch.getId())) {
                a.fulfil(session);
                return List.of();
            }
        }
        if (todays.stream().anyMatch(a -> a.getBranch().getId().equals(branch.getId()))) {
            return List.of(); // already fulfilled once today at this branch: a second visit is still on plan
        }
        return todays.stream().map(a -> a.getBranch().getName()).distinct().toList();
    }

    /** Branch ids this trainer is scheduled at today (used to prefer them when picking the nearest branch). */
    @Transactional(readOnly = true)
    public List<Long> scheduledBranchIdsToday(Long trainerId) {
        return assignments.findByTrainerIdAndDateOrderByStartTimeAscIdAsc(trainerId, today()).stream()
                .map(a -> a.getBranch().getId()).distinct().toList();
    }

    private void checkDate(LocalDate date) {
        LocalDate today = today();
        if (date.isBefore(today)) {
            throw ApiException.badRequest("DATE_IN_PAST", "Pick today or a future date");
        }
        if (date.isAfter(today.plusDays(MAX_DAYS_AHEAD))) {
            throw ApiException.badRequest("DATE_TOO_FAR", "Schedule at most a year ahead");
        }
    }

    private User activeTrainer(Long id) {
        User u = users.findById(id).filter(x -> x.getRole() == Role.TRAINER)
                .orElseThrow(() -> ApiException.notFound("Trainer"));
        if (!u.isActive()) {
            throw ApiException.badRequest("TRAINER_INACTIVE", "This trainer is deactivated");
        }
        return u;
    }

    private Branch activeBranch(Long id) {
        Branch b = branches.findById(id).orElseThrow(() -> ApiException.notFound("Branch"));
        if (!b.isActive()) {
            throw ApiException.badRequest("BRANCH_INACTIVE", "This branch is closed");
        }
        return b;
    }

    private Assignment find(Long id) {
        return assignments.findById(id).orElseThrow(() -> ApiException.notFound("Assignment"));
    }

    private static Long currentUserId() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof AuthUser u ? u.id() : null;
    }

    private static String clean(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static String label(Assignment a) {
        return a.getTrainer().getFullName() + " → " + a.getBranch().getName() + " on "
                + a.getDate().format(DateTimeFormatter.ISO_LOCAL_DATE);
    }

    static AssignmentStatus status(Assignment a, LocalDate today) {
        if (a.isFulfilled()) {
            return AssignmentStatus.DONE;
        }
        if (a.getDate().isBefore(today)) {
            return AssignmentStatus.MISSED;
        }
        return a.getDate().isEqual(today) ? AssignmentStatus.TODAY : AssignmentStatus.UPCOMING;
    }

    static AssignmentResponse toResponse(Assignment a, LocalDate today) {
        Branch b = a.getBranch();
        return new AssignmentResponse(a.getId(), a.getTrainer().getId(), a.getTrainer().getFullName(), b.getId(),
                b.getCode(), b.getName(), b.getAddress(), b.getLatitude(), b.getLongitude(), a.getDate(),
                a.getStartTime(), a.getTopic(), a.getNotes(), status(a, today),
                a.getSession() == null ? null : a.getSession().getId());
    }
}
