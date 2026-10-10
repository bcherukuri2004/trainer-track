package com.airexon.trainertrack.branch;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.airexon.trainertrack.branch.dto.BranchDtos.BranchRequest;
import com.airexon.trainertrack.branch.dto.BranchDtos.BranchResponse;
import com.airexon.trainertrack.branch.dto.BranchDtos.StatusRequest;
import com.airexon.trainertrack.common.PageResponse;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/admin/branches")
public class BranchAdminController {

    private final BranchService branches;

    public BranchAdminController(BranchService branches) {
        this.branches = branches;
    }

    @GetMapping
    public PageResponse<BranchResponse> list(@RequestParam(required = false) String q,
            @RequestParam(required = false) Boolean active, @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return branches.list(q, active, page, size);
    }

    @GetMapping("/options")
    public List<BranchResponse> options() {
        return branches.listAll();
    }

    @GetMapping("/{id}")
    public BranchResponse get(@PathVariable Long id) {
        return branches.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BranchResponse create(@Valid @RequestBody BranchRequest body) {
        return branches.create(body);
    }

    @PutMapping("/{id}")
    public BranchResponse update(@PathVariable Long id, @Valid @RequestBody BranchRequest body) {
        return branches.update(id, body);
    }

    @PatchMapping("/{id}/status")
    public BranchResponse setStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest body) {
        return branches.setActive(id, body.active());
    }

    @PostMapping("/{id}/qr/regenerate")
    public BranchResponse regenerateQr(@PathVariable Long id) {
        return branches.regenerateQr(id);
    }
}
