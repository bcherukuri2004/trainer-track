package com.airexon.trainertrack.verification;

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
import com.airexon.trainertrack.verification.dto.VerificationDtos.VerificationAttemptResponse;

import jakarta.persistence.criteria.Predicate;

@RestController
@RequestMapping("/api/admin/verifications")
public class VerificationAdminController {

    private final VerificationAttemptRepository attempts;
    private final AppProperties props;

    public VerificationAdminController(VerificationAttemptRepository attempts, AppProperties props) {
        this.attempts = attempts;
        this.props = props;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public PageResponse<VerificationAttemptResponse> search(@RequestParam(required = false) Long trainerId,
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) VerificationType type,
            @RequestParam(required = false) Boolean success,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size) {
        DateRange range = DateRange.optional(from, to, props.timezone());
        Specification<VerificationAttempt> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (trainerId != null) {
                p.add(cb.equal(root.get("trainer").get("id"), trainerId));
            }
            if (branchId != null) {
                p.add(cb.equal(root.get("branch").get("id"), branchId));
            }
            if (type != null) {
                p.add(cb.equal(root.get("type"), type));
            }
            if (success != null) {
                p.add(cb.equal(root.get("success"), success));
            }
            if (range.start() != null) {
                p.add(cb.greaterThanOrEqualTo(root.get("createdAt"), range.start()));
            }
            if (range.end() != null) {
                p.add(cb.lessThan(root.get("createdAt"), range.end()));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
        return PageResponse.of(attempts.findAll(spec, Pages.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))),
                VerificationAdminController::toResponse);
    }

    public static VerificationAttemptResponse toResponse(VerificationAttempt a) {
        return new VerificationAttemptResponse(a.getId(), a.getCreatedAt(), a.getTrainer().getId(),
                a.getTrainer().getFullName(), a.getBranch() == null ? null : a.getBranch().getId(),
                a.getBranch() == null ? null : a.getBranch().getName(),
                a.getSession() == null ? null : a.getSession().getId(), a.getType(), a.isSuccess(), a.getLatitude(),
                a.getLongitude(), a.getAccuracyM(), a.getDistanceM(), a.getFailureReason());
    }
}
