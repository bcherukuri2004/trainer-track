package com.airexon.trainertrack.session;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.jpa.domain.Specification;

import jakarta.persistence.criteria.Predicate;

public final class SessionFilters {

    private SessionFilters() {
    }

    public static Specification<TrainingSession> of(Long trainerId, Long branchId, SessionStatus status,
            Boolean flagged, Instant from, Instant to) {
        return (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (trainerId != null) {
                p.add(cb.equal(root.get("trainer").get("id"), trainerId));
            }
            if (branchId != null) {
                p.add(cb.equal(root.get("branch").get("id"), branchId));
            }
            if (status != null) {
                p.add(cb.equal(root.get("status"), status));
            }
            if (flagged != null) {
                p.add(cb.equal(root.get("flagged"), flagged));
            }
            if (from != null) {
                p.add(cb.greaterThanOrEqualTo(root.get("startedAt"), from));
            }
            if (to != null) {
                p.add(cb.lessThan(root.get("startedAt"), to));
            }
            if (query != null && Long.class != query.getResultType() && long.class != query.getResultType()) {
                root.fetch("trainer");
                root.fetch("branch");
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
    }
}
