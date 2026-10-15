package com.airexon.trainertrack.assignment;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.airexon.trainertrack.assignment.AssignmentDtos.AssignmentRequest;
import com.airexon.trainertrack.assignment.AssignmentDtos.AssignmentResponse;
import com.airexon.trainertrack.auth.AuthUser;
import com.airexon.trainertrack.common.PageResponse;

import jakarta.validation.Valid;

@RestController
public class AssignmentController {

    private final AssignmentService service;

    public AssignmentController(AssignmentService service) {
        this.service = service;
    }

    @GetMapping("/api/admin/assignments")
    public PageResponse<AssignmentResponse> search(@RequestParam(required = false) Long trainerId,
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size) {
        return service.search(trainerId, branchId, from, to, page, size);
    }

    @PostMapping("/api/admin/assignments")
    @ResponseStatus(HttpStatus.CREATED)
    public AssignmentResponse create(@Valid @RequestBody AssignmentRequest body) {
        return service.create(body);
    }

    @PutMapping("/api/admin/assignments/{id}")
    public AssignmentResponse update(@PathVariable Long id, @Valid @RequestBody AssignmentRequest body) {
        return service.update(id, body);
    }

    @DeleteMapping("/api/admin/assignments/{id}")
    public ResponseEntity<Void> cancel(@PathVariable Long id) {
        service.cancel(id);
        return ResponseEntity.noContent().build();
    }

    /** The signed-in trainer's own plan (today + 14 days). */
    @GetMapping("/api/trainer/assignments")
    public List<AssignmentResponse> mine(@AuthenticationPrincipal AuthUser me) {
        return service.upcomingFor(me.id());
    }
}
