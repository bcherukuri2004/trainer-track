package com.airexon.trainertrack.user;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.airexon.trainertrack.auth.AuthUser;
import com.airexon.trainertrack.user.dto.TrainerDtos.CreateTrainerRequest;
import com.airexon.trainertrack.user.dto.TrainerDtos.ResetPasswordRequest;
import com.airexon.trainertrack.user.dto.TrainerDtos.StatusRequest;
import com.airexon.trainertrack.user.dto.TrainerDtos.TrainerResponse;
import com.airexon.trainertrack.user.dto.TrainerDtos.UpdateTrainerRequest;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/admin/admins")
public class AdminAccountController {

    private final AdminAccountService admins;

    public AdminAccountController(AdminAccountService admins) {
        this.admins = admins;
    }

    @GetMapping
    public List<TrainerResponse> list() {
        return admins.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TrainerResponse create(@Valid @RequestBody CreateTrainerRequest body) {
        return admins.create(body);
    }

    @PutMapping("/{id}")
    public TrainerResponse update(@PathVariable Long id, @Valid @RequestBody UpdateTrainerRequest body) {
        return admins.update(id, body);
    }

    @PatchMapping("/{id}/status")
    public TrainerResponse setStatus(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
            @Valid @RequestBody StatusRequest body) {
        return admins.setActive(me.id(), id, body.active());
    }

    @PostMapping("/{id}/reset-password")
    public ResponseEntity<Void> resetPassword(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
            @Valid @RequestBody ResetPasswordRequest body) {
        admins.resetPassword(me.id(), id, body.newPassword());
        return ResponseEntity.noContent().build();
    }
}
