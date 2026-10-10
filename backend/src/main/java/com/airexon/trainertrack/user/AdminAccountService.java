package com.airexon.trainertrack.user;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.airexon.trainertrack.common.ApiException;
import com.airexon.trainertrack.user.dto.TrainerDtos.CreateTrainerRequest;
import com.airexon.trainertrack.user.dto.TrainerDtos.TrainerResponse;
import com.airexon.trainertrack.user.dto.TrainerDtos.UpdateTrainerRequest;

/**
 * Administrator accounts. Shares the person fields and request shapes with trainers. Guards against
 * locking everyone out: you can't deactivate yourself, and the last active admin can't be deactivated.
 */
@Service
public class AdminAccountService {

    private final UserRepository users;
    private final PasswordEncoder encoder;

    public AdminAccountService(UserRepository users, PasswordEncoder encoder) {
        this.users = users;
        this.encoder = encoder;
    }

    @Transactional(readOnly = true)
    public List<TrainerResponse> list() {
        return users.findByRoleOrderByFullNameAsc(Role.ADMIN).stream().map(TrainerService::toResponse).toList();
    }

    @Transactional
    public TrainerResponse create(CreateTrainerRequest req) {
        String email = TrainerService.normaliseEmail(req.email());
        if (users.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("EMAIL_TAKEN", "A user with this email already exists");
        }
        PasswordPolicy.check(req.password());
        return TrainerService.toResponse(users.save(new User(req.fullName().trim(), email,
                TrainerService.blankToNull(req.phone()), encoder.encode(req.password()), Role.ADMIN)));
    }

    @Transactional
    public TrainerResponse update(Long id, UpdateTrainerRequest req) {
        User u = find(id);
        String email = TrainerService.normaliseEmail(req.email());
        if (!email.equalsIgnoreCase(u.getEmail()) && users.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("EMAIL_TAKEN", "A user with this email already exists");
        }
        u.setFullName(req.fullName().trim());
        u.setEmail(email);
        u.setPhone(TrainerService.blankToNull(req.phone()));
        return TrainerService.toResponse(u);
    }

    @Transactional
    public TrainerResponse setActive(Long actingAdminId, Long id, boolean active) {
        // Lock all admin rows first so two admins deactivating each other can't both succeed.
        List<User> admins = users.findByRoleForUpdate(Role.ADMIN);
        User u = admins.stream().filter(a -> a.getId().equals(id)).findFirst()
                .orElseThrow(() -> ApiException.notFound("Administrator"));
        if (u.isActive() == active) {
            return TrainerService.toResponse(u);
        }
        if (!active) {
            if (id.equals(actingAdminId)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "CANNOT_DEACTIVATE_SELF",
                        "You can't deactivate your own account");
            }
            long stillActive = admins.stream().filter(User::isActive).count();
            if (stillActive <= 1) {
                throw new ApiException(HttpStatus.CONFLICT, "LAST_ADMIN",
                        "At least one administrator must stay active");
            }
            u.revokeTokens();
        }
        u.setActive(active);
        return TrainerService.toResponse(u);
    }

    @Transactional
    public void resetPassword(Long actingAdminId, Long id, String newPassword) {
        if (id.equals(actingAdminId)) {
            throw ApiException.badRequest("USE_CHANGE_PASSWORD",
                    "Change your own password from Account, which checks your current password");
        }
        User u = find(id);
        PasswordPolicy.check(newPassword);
        u.setPasswordHash(encoder.encode(newPassword));
        u.revokeTokens();
    }

    private User find(Long id) {
        return users.findById(id).filter(u -> u.getRole() == Role.ADMIN)
                .orElseThrow(() -> ApiException.notFound("Administrator"));
    }
}
