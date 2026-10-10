package com.airexon.trainertrack.auth;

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

/** Login / logout tracking for administrators. */
@RestController
@RequestMapping("/api/admin/auth-events")
public class AuthEventAdminController {

    public record AuthEventResponse(Long id, Instant createdAt, Long userId, String userName, String email,
            AuthEventType type, String ipAddress, String userAgent) {
    }

    private final AuthEventRepository events;
    private final AppProperties props;

    public AuthEventAdminController(AuthEventRepository events, AppProperties props) {
        this.events = events;
        this.props = props;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public PageResponse<AuthEventResponse> search(@RequestParam(required = false) Long userId,
            @RequestParam(required = false) AuthEventType type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size) {
        DateRange range = DateRange.optional(from, to, props.timezone());
        Specification<AuthEvent> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (userId != null) {
                p.add(cb.equal(root.get("user").get("id"), userId));
            }
            if (type != null) {
                p.add(cb.equal(root.get("type"), type));
            }
            if (range.start() != null) {
                p.add(cb.greaterThanOrEqualTo(root.get("createdAt"), range.start()));
            }
            if (range.end() != null) {
                p.add(cb.lessThan(root.get("createdAt"), range.end()));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
        return PageResponse.of(events.findAll(spec, Pages.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))),
                e -> new AuthEventResponse(e.getId(), e.getCreatedAt(), e.getUser() == null ? null : e.getUser().getId(),
                        e.getUser() == null ? null : e.getUser().getFullName(), e.getEmail(), e.getType(),
                        e.getIpAddress(), e.getUserAgent()));
    }
}
