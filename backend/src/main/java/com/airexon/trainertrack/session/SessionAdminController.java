package com.airexon.trainertrack.session;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.airexon.trainertrack.common.PageResponse;
import com.airexon.trainertrack.session.dto.SessionDtos.CloseSessionRequest;
import com.airexon.trainertrack.session.dto.SessionDtos.SessionResponse;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/admin/sessions")
public class SessionAdminController {

    private final SessionService sessions;

    public SessionAdminController(SessionService sessions) {
        this.sessions = sessions;
    }

    @GetMapping
    public PageResponse<SessionResponse> search(@RequestParam(required = false) Long trainerId,
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) SessionStatus status,
            @RequestParam(required = false) Boolean flagged,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size) {
        return sessions.search(trainerId, branchId, status, flagged, from, to, page, size);
    }

    @GetMapping("/active")
    public List<SessionResponse> active() {
        return sessions.activeSessions();
    }

    @GetMapping("/{id}")
    public SessionResponse get(@PathVariable Long id) {
        return sessions.get(id);
    }

    @PostMapping("/{id}/close")
    public SessionResponse close(@PathVariable Long id, @Valid @RequestBody(required = false) CloseSessionRequest body) {
        return sessions.adminClose(id, body == null ? null : body.reason());
    }
}
