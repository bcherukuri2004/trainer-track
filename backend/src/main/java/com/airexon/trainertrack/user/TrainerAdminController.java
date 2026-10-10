package com.airexon.trainertrack.user;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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

import com.airexon.trainertrack.common.PageResponse;
import com.airexon.trainertrack.user.dto.TrainerDtos.CreateTrainerRequest;
import com.airexon.trainertrack.user.dto.TrainerDtos.ResetPasswordRequest;
import com.airexon.trainertrack.user.dto.TrainerDtos.StatusRequest;
import com.airexon.trainertrack.user.dto.TrainerDtos.TrainerDetailResponse;
import com.airexon.trainertrack.user.dto.TrainerDtos.TrainerResponse;
import com.airexon.trainertrack.user.dto.TrainerDtos.UpdateTrainerRequest;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/admin/trainers")
public class TrainerAdminController {

    private final TrainerService trainers;

    public TrainerAdminController(TrainerService trainers) {
        this.trainers = trainers;
    }

    @GetMapping
    public PageResponse<TrainerResponse> list(@RequestParam(required = false) String q,
            @RequestParam(required = false) Boolean active, @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return trainers.list(q, active, page, size);
    }

    /** Compact list of every trainer, for filter dropdowns. */
    @GetMapping("/options")
    public List<TrainerResponse> options() {
        return trainers.listAllForFilters();
    }

    @GetMapping("/{id}")
    public TrainerDetailResponse get(@PathVariable Long id) {
        return trainers.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TrainerResponse create(@Valid @RequestBody CreateTrainerRequest body) {
        return trainers.create(body);
    }

    @PutMapping("/{id}")
    public TrainerResponse update(@PathVariable Long id, @Valid @RequestBody UpdateTrainerRequest body) {
        return trainers.update(id, body);
    }

    @PatchMapping("/{id}/status")
    public TrainerResponse setStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest body) {
        return trainers.setActive(id, body.active());
    }

    @PostMapping("/{id}/reset-password")
    public ResponseEntity<Void> resetPassword(@PathVariable Long id, @Valid @RequestBody ResetPasswordRequest body) {
        trainers.resetPassword(id, body.newPassword());
        return ResponseEntity.noContent().build();
    }
}
