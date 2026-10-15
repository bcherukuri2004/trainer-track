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
import com.airexon.trainertrack.common.PageResponse;
import com.airexon.trainertrack.session.dto.SessionDtos.EndSessionRequest;
import com.airexon.trainertrack.session.dto.SessionDtos.EndSessionResponse;
import com.airexon.trainertrack.session.dto.SessionDtos.SessionResponse;
import com.airexon.trainertrack.session.dto.SessionDtos.StartSessionRequest;
import com.airexon.trainertrack.session.dto.SessionDtos.TrainerDashboardResponse;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/trainer")
public class TrainerController {

    private final SessionService sessions;

    public TrainerController(SessionService sessions) {
        this.sessions = sessions;
    }

    @GetMapping("/dashboard")
    public TrainerDashboardResponse dashboard(@AuthenticationPrincipal AuthUser me) {
        return sessions.trainerDashboard(me.id());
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
