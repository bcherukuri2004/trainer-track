package com.airexon.trainertrack.branch;

import com.airexon.trainertrack.audit.AuditService.Diff;
import com.airexon.trainertrack.audit.AuditService;
import com.airexon.trainertrack.audit.AuditAction;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.airexon.trainertrack.branch.dto.BranchDtos.BranchRequest;
import com.airexon.trainertrack.branch.dto.BranchDtos.BranchResponse;
import com.airexon.trainertrack.branch.dto.BranchDtos.TrainerBranchResponse;
import com.airexon.trainertrack.common.ApiException;
import com.airexon.trainertrack.common.PageResponse;
import com.airexon.trainertrack.common.Pages;
import com.airexon.trainertrack.user.TrainerService;

import jakarta.persistence.criteria.Predicate;

@Service
public class BranchService {

    private final BranchRepository branches;
    private final AuditService audit;

    public BranchService(BranchRepository branches, AuditService audit) {
        this.audit = audit;
        this.branches = branches;
    }

    @Transactional(readOnly = true)
    public PageResponse<BranchResponse> list(String q, Boolean active, Integer page, Integer size) {
        Specification<Branch> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (active != null) {
                p.add(cb.equal(root.get("active"), active));
            }
            if (q != null && !q.isBlank()) {
                String like = "%" + TrainerService.escapeLike(q.trim().toLowerCase(Locale.ROOT)) + "%";
                p.add(cb.or(cb.like(cb.lower(root.get("name")), like, '\\'),
                        cb.like(cb.lower(root.get("code")), like, '\\'),
                        cb.like(cb.lower(cb.coalesce(root.get("address"), "")), like, '\\')));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
        return PageResponse.of(branches.findAll(spec, Pages.of(page, size, Sort.by("name").ascending())),
                BranchService::toResponse);
    }

    @Transactional(readOnly = true)
    public List<BranchResponse> listAll() {
        return branches.findAll(Sort.by("name")).stream().map(BranchService::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<TrainerBranchResponse> listActiveForTrainer() {
        return branches.findByActiveTrueOrderByNameAsc().stream()
                .map(b -> new TrainerBranchResponse(b.getId(), b.getCode(), b.getName(), b.getAddress(),
                        b.getLatitude(), b.getLongitude(), b.getRadiusMeters()))
                .toList();
    }

    @Transactional(readOnly = true)
    public BranchResponse get(Long id) {
        return toResponse(find(id));
    }

    @Transactional
    public BranchResponse create(BranchRequest req) {
        String code = req.code().trim().toUpperCase(Locale.ROOT);
        if (branches.existsByCodeIgnoreCase(code)) {
            throw ApiException.conflict("BRANCH_CODE_TAKEN", "A branch with this code already exists");
        }
        Branch b = branches.save(new Branch(code, req.name().trim(), blankToNull(req.address()), req.latitude(),
                req.longitude(), req.radiusMeters(), QrCodes.newToken()));
        audit.record(AuditAction.BRANCH_CREATED, "BRANCH", b.getId(), b.getName(), b.getCode() + " at "
                + b.getLatitude() + ", " + b.getLongitude() + ", radius " + b.getRadiusMeters() + " m");
        return toResponse(b);
    }

    @Transactional
    public BranchResponse update(Long id, BranchRequest req) {
        Branch b = find(id);
        String code = req.code().trim().toUpperCase(Locale.ROOT);
        if (!code.equalsIgnoreCase(b.getCode()) && branches.existsByCodeIgnoreCase(code)) {
            throw ApiException.conflict("BRANCH_CODE_TAKEN", "A branch with this code already exists");
        }
        Diff diff = new Diff().field("code", b.getCode(), code).field("name", b.getName(), req.name().trim())
                .field("address", b.getAddress(), blankToNull(req.address()))
                .field("latitude", b.getLatitude(), req.latitude()).field("longitude", b.getLongitude(), req.longitude())
                .field("radius (m)", b.getRadiusMeters(), req.radiusMeters());
        if (!diff.isEmpty()) {
            audit.record(AuditAction.BRANCH_UPDATED, "BRANCH", b.getId(), req.name().trim(), diff.toString());
        }
        b.setCode(code);
        b.setName(req.name().trim());
        b.setAddress(blankToNull(req.address()));
        b.setLatitude(req.latitude());
        b.setLongitude(req.longitude());
        b.setRadiusMeters(req.radiusMeters());
        return toResponse(b);
    }

    @Transactional
    public BranchResponse setActive(Long id, boolean active) {
        Branch b = find(id);
        if (b.isActive() != active) {
            b.setActive(active);
            audit.record(active ? AuditAction.BRANCH_REOPENED : AuditAction.BRANCH_CLOSED, "BRANCH", b.getId(),
                    b.getName(), null);
        }
        return toResponse(b);
    }

    /** Issues a new QR secret; previously printed codes for this branch stop working. */
    @Transactional
    public BranchResponse regenerateQr(Long id) {
        Branch b = find(id);
        b.rotateQrToken(QrCodes.newToken());
        audit.record(AuditAction.BRANCH_QR_REISSUED, "BRANCH", b.getId(), b.getName(),
                "Previously printed QR codes stopped working");
        return toResponse(b);
    }

    private Branch find(Long id) {
        return branches.findById(id).orElseThrow(() -> ApiException.notFound("Branch"));
    }

    public static BranchResponse toResponse(Branch b) {
        return new BranchResponse(b.getId(), b.getCode(), b.getName(), b.getAddress(), b.getLatitude(),
                b.getLongitude(), b.getRadiusMeters(), b.isActive(), QrCodes.payload(b), b.getQrGeneratedAt(),
                b.getCreatedAt());
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
