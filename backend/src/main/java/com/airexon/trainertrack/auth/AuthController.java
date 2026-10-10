package com.airexon.trainertrack.auth;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.airexon.trainertrack.auth.dto.AuthDtos.ChangePasswordRequest;
import com.airexon.trainertrack.auth.dto.AuthDtos.LoginRequest;
import com.airexon.trainertrack.auth.dto.AuthDtos.LoginResponse;
import com.airexon.trainertrack.auth.dto.AuthDtos.MeResponse;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest body, HttpServletRequest req) {
        return auth.login(body.email(), body.password(), req.getRemoteAddr(), req.getHeader("User-Agent"));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal AuthUser user, HttpServletRequest req) {
        auth.logout(user, req.getRemoteAddr(), req.getHeader("User-Agent"));
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    public MeResponse me(@AuthenticationPrincipal AuthUser user) {
        return auth.me(user);
    }

    @PostMapping("/change-password")
    public LoginResponse changePassword(@AuthenticationPrincipal AuthUser user,
            @Valid @RequestBody ChangePasswordRequest body) {
        return auth.changePassword(user, body.currentPassword(), body.newPassword());
    }
}
