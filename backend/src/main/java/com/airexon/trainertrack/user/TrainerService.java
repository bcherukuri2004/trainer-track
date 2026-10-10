package com.airexon.trainertrack.user;

import com.airexon.trainertrack.audit.AuditService.Diff;
import com.airexon.trainertrack.audit.AuditService;
import com.airexon.trainertrack.audit.AuditAction;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.airexon.trainertrack.common.ApiException;
import com.airexon.trainertrack.common.PageResponse;
import com.airexon.trainertrack.common.Pages;
import com.airexon.trainertrack.session.EndReason;
import com.airexon.trainertrack.session.SessionStatus;
import com.airexon.trainertrack.session.TrainingSession;
import com.airexon.trainertrack.session.TrainingSessionRepository;
import com.airexon.trainertrack.user.dto.TrainerDtos.CreateTrainerRequest;
import com.airexon.trainertrack.user.dto.TrainerDtos.TrainerDetailResponse;
import com.airexon.trainertrack.user.dto.TrainerDtos.TrainerResponse;
import com.airexon.trainertrack.user.dto.TrainerDtos.UpdateTrainerRequest;
import com.airexon.trainertrack.verification.VerificationAttempt;
import com.airexon.trainertrack.verification.VerificationAttemptRepository;

import jakarta.persistence.criteria.Predicate;

@Service
public class TrainerService {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final TrainingSessionRepository sessions;
    private final VerificationAttemptRepository verifications;
    private final AuditService audit;

    public TrainerService(UserRepository users, PasswordEncoder encoder, TrainingSessionRepository sessions,
            VerificationAttemptRepository verifications, AuditService audit) {
        this.audit = audit;
        this.users = users;
        this.encoder = encoder;
        this.sessions = sessions;
        this.verifications = verifications;
    }

    @Transactional(readOnly = true)
    public PageResponse<TrainerResponse> list(String q, Boolean active, Integer page, Integer size) {
        Specification<User> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            p.add(cb.equal(root.get("role"), Role.TRAINER));
            if (active != null) {
                p.add(cb.equal(root.get("active"), active));
            }
            if (q != null && !q.isBlank()) {
                String like = "%" + escapeLike(q.trim().toLowerCase(Locale.ROOT)) + "%";
                p.add(cb.or(cb.like(cb.lower(root.get("fullName")), like, '\\'),
                        cb.like(cb.lower(root.get("email")), like, '\\'),
                        cb.like(cb.lower(cb.coalesce(root.get("phone"), "")), like, '\\')));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
        return PageResponse.of(users.findAll(spec, Pages.of(page, size, Sort.by("fullName").ascending())),
                TrainerService::toResponse);
    }

    @Transactional(readOnly = true)
    public List<TrainerResponse> listAllForFilters() {
        return users.findByRoleOrderByFullNameAsc(Role.TRAINER).stream().map(TrainerService::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public TrainerDetailResponse get(Long id) {
        User u = findTrainer(id);
        Specification<TrainingSession> byTrainer = (r, q, cb) -> cb.equal(r.get("trainer").get("id"), id);
        long total = sessions.count(byTrainer);
        long completed = sessions.count(byTrainer.and((r, q, cb) -> cb.equal(r.get("status"), SessionStatus.COMPLETED)));
        long seconds = sessions.sumCompletedSecondsForTrainerSince(id, Instant.EPOCH);
        Long activeId = sessions.findFirstByTrainerIdAndStatus(id, SessionStatus.ACTIVE).map(TrainingSession::getId)
                .orElse(null);
        Instant last = sessions.findByTrainerIdOrderByStartedAtDesc(id, Pages.of(0, 1, Sort.unsorted())).stream()
                .findFirst().map(TrainingSession::getStartedAt).orElse(null);
        Specification<VerificationAttempt> failed = (r, q, cb) -> cb.and(cb.equal(r.get("trainer").get("id"), id),
                cb.isFalse(r.get("success")));
        long failedCount = verifications.count(failed);
        return new TrainerDetailResponse(toResponse(u), total, completed, seconds, activeId, last, failedCount);
    }

    @Transactional
    public TrainerResponse create(CreateTrainerRequest req) {
        String email = normaliseEmail(req.email());
        if (users.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("EMAIL_TAKEN", "A user with this email already exists");
        }
        PasswordPolicy.check(req.password());
        User u = users.save(new User(req.fullName().trim(), email, blankToNull(req.phone()),
                encoder.encode(req.password()), Role.TRAINER));
        audit.record(AuditAction.TRAINER_CREATED, "TRAINER", u.getId(), u.getFullName(), u.getEmail());
        return toResponse(u);
    }

    @Transactional
    public TrainerResponse update(Long id, UpdateTrainerRequest req) {
        User u = findTrainer(id);
        String email = normaliseEmail(req.email());
        if (!email.equalsIgnoreCase(u.getEmail()) && users.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("EMAIL_TAKEN", "A user with this email already exists");
        }
        Diff diff = new Diff().field("name", u.getFullName(), req.fullName().trim()).field("email", u.getEmail(), email)
                .field("phone", u.getPhone(), blankToNull(req.phone()));
        u.setFullName(req.fullName().trim());
        u.setEmail(email);
        u.setPhone(blankToNull(req.phone()));
        if (!diff.isEmpty()) {
            audit.record(AuditAction.TRAINER_UPDATED, "TRAINER", u.getId(), u.getFullName(), diff.toString());
        }
        return toResponse(u);
    }

    /**
     * Deactivating signs the trainer out everywhere and closes any open session (flagged for review),
     * so a disabled account can never leave a session running.
     */
    @Transactional
    public TrainerResponse setActive(Long id, boolean active) {
        // Same row lock as session start/end, so a start can't slip in while we deactivate.
        User u = users.findByIdForUpdate(id).filter(x -> x.getRole() == Role.TRAINER)
                .orElseThrow(() -> ApiException.notFound("Trainer"));
        if (u.isActive() == active) {
            return toResponse(u);
        }
        u.setActive(active);
        String details = null;
        if (!active) {
            u.revokeTokens();
            var open = sessions.findFirstByTrainerIdAndStatus(id, SessionStatus.ACTIVE);
            if (open.isPresent()) {
                open.get().complete(Instant.now(), EndReason.ADMIN_CLOSED, null, null, null, null, null);
                open.get().flag("Closed because the trainer was deactivated");
                details = "Running session #" + open.get().getId() + " was closed";
            }
        }
        audit.record(active ? AuditAction.TRAINER_REACTIVATED : AuditAction.TRAINER_DEACTIVATED, "TRAINER", u.getId(),
                u.getFullName(), details);
        return toResponse(u);
    }

    @Transactional
    public void resetPassword(Long id, String newPassword) {
        User u = findTrainer(id);
        PasswordPolicy.check(newPassword);
        u.setPasswordHash(encoder.encode(newPassword));
        u.revokeTokens();
        audit.record(AuditAction.TRAINER_PASSWORD_RESET, "TRAINER", u.getId(), u.getFullName(), null);
    }

    private User findTrainer(Long id) {
        return users.findById(id).filter(u -> u.getRole() == Role.TRAINER)
                .orElseThrow(() -> ApiException.notFound("Trainer"));
    }

    public static TrainerResponse toResponse(User u) {
        return new TrainerResponse(u.getId(), u.getFullName(), u.getEmail(), u.getPhone(), u.isActive(),
                u.getLastLoginAt(), u.getCreatedAt());
    }

    static String normaliseEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    public static String escapeLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
