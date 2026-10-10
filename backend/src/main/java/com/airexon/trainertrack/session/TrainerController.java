package com.airexon.trainertrack.session;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.airexon.trainertrack.auth.AuthUser;
import com.airexon.trainertrack.branch.BranchService;
import com.airexon.trainertrack.branch.dto.BranchDtos.TrainerBranchResponse;
import com.airexon.trainertrack.common.PageResponse;
import com.airexon.trainertrack.session.dto.SessionDtos.EndSessionRequest;
import com.airexon.trainertrack.session.dto.SessionDtos.EndSessionResponse;
import com.airexon.trainertrack.session.dto.SessionDtos.SessionResponse;
import com.airexon.trainertrack.session.dto.SessionDtos.StartSessionRequest;
import com.airexon.trainertrack.session.dto.SessionDtos.TrainerDashboardResponse;
import com.airexon.trainertrack.verification.dto.VerificationDtos.GpsCheckRequest;
import com.airexon.trainertrack.verification.dto.VerificationDtos.GpsResult;
import com.airexon.trainertrack.verification.dto.VerificationDtos.QrCheckRequest;
import com.airexon.trainertrack.verification.dto.VerificationDtos.QrResult;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/trainer")
public class TrainerController {

    private final SessionService sessions;
    private final BranchService branches;

    public TrainerController(SessionService sessions, BranchService branches) {
        this.sessions = sessions;
        this.branches = branches;
    }

    @GetMapping("/dashboard")
    public TrainerDashboardResponse dashboard(@AuthenticationPrincipal AuthUser me) {
        return sessions.trainerDashboard(me.id());
    }

    @GetMapping("/branches")
    public List<TrainerBranchResponse> branches() {
        return branches.listActiveForTrainer();
    }

    @PostMapping("/verify/gps")
    public GpsResult verifyGps(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody GpsCheckRequest body) {
        return sessions.previewGps(me.id(), body);
    }

    @PostMapping("/verify/qr")
    public QrResult verifyQr(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody QrCheckRequest body) {
        return sessions.previewQr(me.id(), body);
    }

    @PostMapping("/sessions/start")
    @ResponseStatus(HttpStatus.CREATED)
    public SessionResponse start(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody StartSessionRequest body) {
        return sessions.start(me.id(), body);
    }

    @PostMapping("/sessions/{id}/end")
    public EndSessionResponse end(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
            @Valid @RequestBody(required = false) EndSessionRequest body) {
        return sessions.end(me.id(), id, body);
    }

    @GetMapping("/sessions/active")
    public ResponseEntity<SessionResponse> active(@AuthenticationPrincipal AuthUser me) {
        return sessions.active(me.id()).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/sessions")
    public PageResponse<SessionResponse> history(@AuthenticationPrincipal AuthUser me,
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) SessionStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size) {
        return sessions.search(me.id(), branchId, status, null, from, to, page, size);
    }
}
