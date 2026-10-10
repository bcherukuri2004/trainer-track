package com.airexon.trainertrack.audit;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.airexon.trainertrack.auth.AuthUser;

/**
 * Writes audit entries inside the caller's transaction, so an entry exists exactly when the change
 * it describes was committed (a rolled-back change leaves no entry).
 */
@Service
public class AuditService {

    private final AdminAuditRepository repo;

    public AuditService(AdminAuditRepository repo) {
        this.repo = repo;
    }

    @Transactional
    public void record(AuditAction action, String targetType, Long targetId, String targetLabel, String details) {
        AuthUser actor = currentUser();
        repo.save(new AdminAudit(actor == null ? null : actor.id(), actor == null ? "System" : actor.fullName(),
                action, targetType, targetId, targetLabel, details));
    }

    private static AuthUser currentUser() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        return a != null && a.getPrincipal() instanceof AuthUser u ? u : null;
    }

    /** Builds "field: old → new; ..." for the fields that actually changed. */
    public static final class Diff {
        private final List<String> parts = new ArrayList<>();

        public Diff field(String name, Object before, Object after) {
            if (!Objects.equals(before, after)) {
                parts.add(name + ": " + show(before) + " → " + show(after));
            }
            return this;
        }

        public boolean isEmpty() {
            return parts.isEmpty();
        }

        @Override
        public String toString() {
            return parts.isEmpty() ? "No changes" : String.join("; ", parts);
        }

        private static String show(Object o) {
            return o == null || (o instanceof String s && s.isBlank()) ? "(empty)" : String.valueOf(o);
        }
    }
}
