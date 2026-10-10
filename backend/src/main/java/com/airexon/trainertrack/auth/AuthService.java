package com.airexon.trainertrack.auth;

import java.time.Instant;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.airexon.trainertrack.auth.dto.AuthDtos.LoginResponse;
import com.airexon.trainertrack.auth.dto.AuthDtos.MeResponse;
import com.airexon.trainertrack.common.ApiException;
import com.airexon.trainertrack.user.PasswordPolicy;
import com.airexon.trainertrack.user.User;
import com.airexon.trainertrack.user.UserRepository;

@Service
public class AuthService {

    /** Hash of a random string; checked when the email is unknown so response time doesn't reveal it. */
    private final String dummyHash;

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final LoginAttemptService attempts;
    private final AuthEventRepository events;

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtService jwt, LoginAttemptService attempts,
            AuthEventRepository events) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
        this.attempts = attempts;
        this.events = events;
        this.dummyHash = encoder.encode("timing-equaliser-" + System.nanoTime());
    }

    @Transactional(noRollbackFor = ApiException.class)
    public LoginResponse login(String rawEmail, String password, String ip, String userAgent) {
        String email = rawEmail.trim().toLowerCase(Locale.ROOT);
        User user = users.findByEmailIgnoreCase(email).orElse(null);
        // Count per real account when it exists, so spelling variants of one email share a counter.
        String accountKey = user != null ? "user:" + user.getId() : "email:" + email;
        if (!attempts.tryAcquire(accountKey, ip)) {
            events.save(new AuthEvent(user, email, AuthEventType.LOGIN_LOCKED, ip, userAgent));
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "ACCOUNT_LOCKED",
                    "Too many failed attempts. Try again later");
        }
        boolean passwordOk = encoder.matches(password, user == null ? dummyHash : user.getPasswordHash());
        if (user == null || !passwordOk) {
            attempts.recordFailure(ip);
            events.save(new AuthEvent(user, email, AuthEventType.LOGIN_FAILED, ip, userAgent));
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid email or password");
        }
        if (!user.isActive()) {
            events.save(new AuthEvent(user, email, AuthEventType.LOGIN_FAILED, ip, userAgent));
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_DISABLED",
                    "Your account is deactivated. Contact an administrator");
        }
        attempts.recordSuccess(accountKey);
        users.touchLastLogin(user.getId(), Instant.now());
        events.save(new AuthEvent(user, email, AuthEventType.LOGIN_SUCCESS, ip, userAgent));
        JwtService.IssuedToken token = jwt.issue(user);
        return new LoginResponse(token.token(), token.expiresAt(), toMe(user));
    }

    /** Revokes every token for the user (all devices). */
    @Transactional
    public void logout(AuthUser principal, String ip, String userAgent) {
        User user = users.findById(principal.id()).orElseThrow(() -> ApiException.notFound("User"));
        user.revokeTokens();
        events.save(new AuthEvent(user, user.getEmail(), AuthEventType.LOGOUT, ip, userAgent));
    }

    @Transactional(readOnly = true)
    public MeResponse me(AuthUser principal) {
        return toMe(users.findById(principal.id()).orElseThrow(() -> ApiException.notFound("User")));
    }

    /** Changes the password and returns a fresh token, since the old ones are revoked. */
    @Transactional
    public LoginResponse changePassword(AuthUser principal, String current, String next) {
        User user = users.findById(principal.id()).orElseThrow(() -> ApiException.notFound("User"));
        if (!encoder.matches(current, user.getPasswordHash())) {
            throw ApiException.badRequest("INVALID_CURRENT_PASSWORD", "Current password is incorrect");
        }
        PasswordPolicy.check(next);
        if (encoder.matches(next, user.getPasswordHash())) {
            throw ApiException.badRequest("PASSWORD_UNCHANGED", "New password must differ from the current one");
        }
        user.setPasswordHash(encoder.encode(next));
        user.revokeTokens();
        users.saveAndFlush(user);
        JwtService.IssuedToken token = jwt.issue(user);
        return new LoginResponse(token.token(), token.expiresAt(), toMe(user));
    }

    static MeResponse toMe(User u) {
        return new MeResponse(u.getId(), u.getFullName(), u.getEmail(), u.getRole());
    }
}
