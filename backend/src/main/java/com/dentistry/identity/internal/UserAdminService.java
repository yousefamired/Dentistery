package com.dentistry.identity.internal;

import com.dentistry.identity.Role;
import com.dentistry.shared.web.ApiException;
import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Admin-only account management. Users are never deleted, only deactivated. */
@Service
class UserAdminService {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final SessionRevoker sessionRevoker;
    private final Clock clock;

    UserAdminService(UserRepository users, PasswordEncoder encoder, SessionRevoker sessionRevoker, Clock clock) {
        this.users = users;
        this.encoder = encoder;
        this.sessionRevoker = sessionRevoker;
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
        if (users.existsByUsername(username)) {
            throw new ApiException(HttpStatus.CONFLICT, "username_taken", "Username already exists");
        }
        Passwords.requireStrong(req.password());
        User user = withAccessRules(() -> User.create(username, req.fullName(), encoder.encode(req.password()),
                req.language(), req.roles(), req.permissions()));
        return UserResponse.from(users.save(user), clock.instant());
    }

    @Transactional
    UserResponse update(long id, UpdateUserRequest req) {
        User user = load(id);
        boolean wasActiveAdmin = user.isActive() && user.getRoles().contains(Role.ADMIN);
        boolean willBeActiveAdmin = req.active() && req.roles().contains(Role.ADMIN);
        if (wasActiveAdmin && !willBeActiveAdmin && users.countByActiveTrueAndRolesContains(Role.ADMIN) <= 1) {
            throw new ApiException(HttpStatus.CONFLICT, "last_admin", "The clinic must keep at least one active admin");
        }

        var oldRoles = user.getRoles();
        var oldPermissions = user.getPermissions();
        boolean oldActive = user.isActive();

        withAccessRules(() -> {
            user.assignAccess(req.roles(), req.permissions());
            return user;
        });
        user.rename(req.fullName());
        user.changeLanguage(req.language());
        user.setActive(req.active());

        boolean accessChanged = !oldRoles.equals(user.getRoles())
                || !oldPermissions.equals(user.getPermissions())
                || oldActive != user.isActive();
        if (accessChanged) {
            sessionRevoker.revokeAll(user.getUsername()); // their next request must log in again
        }
        return UserResponse.from(user, clock.instant());
    }

    @Transactional
    void resetPassword(long id, String newPassword) {
        User user = load(id);
        Passwords.requireStrong(newPassword);
        user.changePassword(encoder.encode(newPassword));
        user.unlock();
        sessionRevoker.revokeAll(user.getUsername());
    }

    private User load(long id) {
        return users.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "user_not_found", "User not found"));
    }

    private static User withAccessRules(java.util.function.Supplier<User> action) {
        try {
            return Objects.requireNonNull(action.get());
        } catch (InvalidAccessException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_access", e.getMessage());
        }
    }
}
