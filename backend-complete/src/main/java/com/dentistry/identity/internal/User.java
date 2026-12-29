package com.dentistry.identity.internal;

import com.dentistry.identity.Language;
import com.dentistry.identity.Permission;
import com.dentistry.identity.Role;
import com.dentistry.shared.web.ApiException;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import org.hibernate.annotations.BatchSize;

/**
 * A staff account. The access rules live here, in one place, instead of being repeated in controllers.
 */
@Entity
@Table(name = "app_user")
class User {

    static final int MAX_FAILED_LOGINS = 5;
    static final Duration LOCK_DURATION = Duration.ofMinutes(15);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String username;
    private String fullName;
    private String passwordHash;
    private Language language;
    private boolean active = true;

    @ElementCollection(fetch = FetchType.EAGER)
    @BatchSize(size = 50) // a list of users asks for the roles of all of them at once
    @CollectionTable(name = "user_role", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "role")
    @Enumerated(EnumType.STRING)
    private Set<Role> roles = new HashSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @BatchSize(size = 50)
    @CollectionTable(name = "user_permission", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "permission")
    @Enumerated(EnumType.STRING)
    private Set<Permission> permissions = new HashSet<>();

    private int failedLoginCount;
    private Instant lockedUntil;

    protected User() {} // for JPA

    static User create(String username, String fullName, String passwordHash, Language language,
                       Set<Role> roles, Set<Permission> permissions) {
        var u = new User();
        u.username = normalizeUsername(username);
        u.fullName = fullName;
        u.passwordHash = passwordHash;
        u.language = language;
        u.assignAccess(roles, permissions);
        return u;
    }

    /** "  Ahmed " and "ahmed" are the same account. */
    static String normalizeUsername(String username) {
        return username.strip().toLowerCase(Locale.ROOT);
    }

    void assignAccess(Set<Role> roles, Set<Permission> permissions) {
        Set<Permission> perms = permissions == null ? Set.of() : permissions;
        if (roles == null || roles.isEmpty()) {
            throw ApiException.badRequest("invalid_access", "At least one role is required");
        }
        for (Permission p : perms) {
            if (p.requiresDentistRole() && !roles.contains(Role.DENTIST)) {
                throw ApiException.badRequest("invalid_access", p + " can only be granted to a dentist");
            }
        }
        this.roles = new HashSet<>(roles);
        this.permissions = new HashSet<>(perms);
    }

    Set<Permission> effectivePermissions() {
        if (roles.contains(Role.ADMIN)) return EnumSet.allOf(Permission.class);
        return permissions.isEmpty() ? EnumSet.noneOf(Permission.class) : EnumSet.copyOf(permissions);
    }

    boolean isLockedAt(Instant now) {
        return lockedUntil != null && now.isBefore(lockedUntil);
    }

    void recordFailedLogin(Instant now) {
        failedLoginCount++;
        if (failedLoginCount >= MAX_FAILED_LOGINS) {
            lockedUntil = now.plus(LOCK_DURATION);
            failedLoginCount = 0;
        }
    }

    void recordSuccessfulLogin() {
        failedLoginCount = 0;
        lockedUntil = null;
    }

    void unlock() {
        failedLoginCount = 0;
        lockedUntil = null;
    }

    void changeLanguage(Language language) {
        this.language = language;
    }

    void changePassword(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    void rename(String fullName) {
        this.fullName = fullName;
    }

    /** "Removing" a user: the account stays so old records still show who did what. */
    void setActive(boolean active) {
        this.active = active;
    }

    Long getId() { return id; }
    String getUsername() { return username; }
    String getFullName() { return fullName; }
    String getPasswordHash() { return passwordHash; }
    Language getLanguage() { return language; }
    boolean isActive() { return active; }
    /** A TreeSet, so the screen always shows them in the same order. */
    Set<Role> getRoles() { return new TreeSet<>(roles); }
    Set<Permission> getPermissions() { return new TreeSet<>(permissions); }
    Instant getLockedUntil() { return lockedUntil; }
}
