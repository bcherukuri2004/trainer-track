package com.airexon.trainertrack.audit;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.airexon.trainertrack.common.DateRange;
import com.airexon.trainertrack.common.PageResponse;
import com.airexon.trainertrack.common.Pages;
import com.airexon.trainertrack.config.AppProperties;

import jakarta.persistence.criteria.Predicate;

/** Read-only history of administrator changes. */
@RestController
@RequestMapping("/api/admin/audit")
public class AuditController {

    public record AuditResponse(Long id, Instant createdAt, Long actorId, String actorName, AuditAction action,
            String targetType, Long targetId, String targetLabel, String details) {
    }

    private final AdminAuditRepository repo;
    private final AppProperties props;

    public AuditController(AdminAuditRepository repo, AppProperties props) {
        this.repo = repo;
        this.props = props;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public PageResponse<AuditResponse> search(@RequestParam(required = false) Long actorId,
            @RequestParam(required = false) AuditAction action,
            @RequestParam(required = false) String targetType,
            @RequestParam(required = false) Long targetId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size) {
        DateRange range = DateRange.optional(from, to, props.timezone());
        Specification<AdminAudit> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (actorId != null) {
                p.add(cb.equal(root.get("actorId"), actorId));
            }
            if (action != null) {
                p.add(cb.equal(root.get("action"), action));
            }
            if (targetType != null && !targetType.isBlank()) {
                p.add(cb.equal(root.get("targetType"), targetType.trim().toUpperCase()));
            }
            if (targetId != null) {
                p.add(cb.equal(root.get("targetId"), targetId));
            }
            if (range.start() != null) {
                p.add(cb.greaterThanOrEqualTo(root.get("createdAt"), range.start()));
            }
            if (range.end() != null) {
                p.add(cb.lessThan(root.get("createdAt"), range.end()));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
        return PageResponse.of(repo.findAll(spec, Pages.of(page, size,
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")))),
                a -> new AuditResponse(a.getId(), a.getCreatedAt(), a.getActorId(), a.getActorName(), a.getAction(),
                        a.getTargetType(), a.getTargetId(), a.getTargetLabel(), a.getDetails()));
    }
}
