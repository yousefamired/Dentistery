package com.dentistry.identity.internal;

import com.dentistry.identity.Role;
import com.dentistry.shared.Violations;
import com.dentistry.shared.web.ApiException;
import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Admin-only account management. Users are never deleted, only deactivated. */
@Service
class UserAdminService {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final RefreshTokenService logins;
    private final Clock clock;

    UserAdminService(UserRepository users, PasswordEncoder encoder, RefreshTokenService logins, Clock clock) {
        this.users = users;
        this.encoder = encoder;
        this.logins = logins;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    List<UserResponse> list() {
        return users.findAll().stream()
                .sorted(Comparator.comparing(User::getFullName, String.CASE_INSENSITIVE_ORDER))
                .map(u -> UserResponse.from(u, clock.instant()))
                .toList();
    }

    @Transactional
    UserResponse create(CreateUserRequest req) {
        String username = User.normalizeUsername(req.username());
        if (users.existsByUsername(username)) throw usernameTaken();
        Passwords.requireStrong(req.password());
        User user = User.create(username, req.fullName(), encoder.encode(req.password()),
                req.language(), req.roles(), req.permissions());
        try {
            return UserResponse.from(users.saveAndFlush(user), clock.instant());
        } catch (DataIntegrityViolationException e) {
            // Somebody else added the same name between the check and now.
            if (Violations.isOf(e, "uq_app_user_username")) throw usernameTaken();
            throw e;
        }
    }

    @Transactional
    UserResponse update(long id, UpdateUserRequest req) {
        var activeAdmins = users.lockActiveWithRole(Role.ADMIN);
        User user = load(id);
        boolean staysAdmin = req.active() && req.roles().contains(Role.ADMIN);
        // Asks for the role once more: while we waited for the lock, another admin may have lost it.
        boolean anotherAdmin = activeAdmins.stream().anyMatch(a -> a.getId() != id && a.getRoles().contains(Role.ADMIN));
        if (!staysAdmin && !anotherAdmin) {
            throw ApiException.conflict("last_admin", "The clinic must keep at least one active admin");
        }

        user.assignAccess(req.roles(), req.permissions());
        user.rename(req.fullName());
        user.changeLanguage(req.language());
        user.setActive(req.active());

        // New roles or permissions need no logout: the next access token, within 5 minutes, already has them.
        if (!user.isActive()) logins.endAllLogins(id);
        return UserResponse.from(user, clock.instant());
    }

    @Transactional
    void resetPassword(long id, String newPassword) {
        User user = load(id);
        Passwords.requireStrong(newPassword);
        user.changePassword(encoder.encode(newPassword));
        user.unlock();
        logins.endAllLogins(id);
    }

    private User load(long id) {
        return users.findForUpdate(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "user_not_found", "User not found"));
    }

    private static ApiException usernameTaken() {
        return ApiException.conflict("username_taken", "Username already exists");
    }
}
