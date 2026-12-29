package com.dentistry.identity.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.dentistry.identity.Language;
import com.dentistry.identity.Permission;
import com.dentistry.identity.Role;
import com.dentistry.shared.web.ApiException;
import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.Test;

class UserTest {

    static User user(Set<Role> roles, Set<Permission> permissions) {
        return User.create("ahmed", "Ahmed Ali", "hash", Language.AR, roles, permissions);
    }

    @Test
    void adminHasEveryPermissionImplicitly() {
        var u = user(Set.of(Role.ADMIN), Set.of());
        assertThat(u.effectivePermissions()).containsExactlyInAnyOrder(Permission.values());
    }

    @Test
    void financeViewRequiresDentistRole() {
        assertThatThrownBy(() -> user(Set.of(Role.RECEPTIONIST), Set.of(Permission.FINANCE_VIEW)))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void payrollManageRequiresDentistRole() {
        assertThatThrownBy(() -> user(Set.of(Role.ASSISTANT), Set.of(Permission.PAYROLL_MANAGE)))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void priceListManageDoesNotRequireDentistRole() {
        var u = user(Set.of(Role.RECEPTIONIST), Set.of(Permission.PRICE_LIST_MANAGE));
        assertThat(u.effectivePermissions()).containsExactly(Permission.PRICE_LIST_MANAGE);
    }

    @Test
    void dentistCanHoldFinanceAndPayroll() {
        var u = user(Set.of(Role.DENTIST), Set.of(Permission.FINANCE_VIEW, Permission.PAYROLL_MANAGE));
        assertThat(u.effectivePermissions()).contains(Permission.FINANCE_VIEW, Permission.PAYROLL_MANAGE);
    }

    @Test
    void oneAccountCanHoldSeveralRoles() {
        assertThat(user(Set.of(Role.RECEPTIONIST, Role.ASSISTANT), Set.of()).getRoles()).hasSize(2);
    }

    @Test
    void atLeastOneRoleRequired() {
        assertThatThrownBy(() -> user(Set.of(), Set.of())).isInstanceOf(ApiException.class);
    }

    @Test
    void usernameIsTrimmedAndLowercased() {
        assertThat(User.create("  Ahmed ", "Ahmed", "h", Language.AR, Set.of(Role.DENTIST), Set.of())
                .getUsername()).isEqualTo("ahmed");
    }

    @Test
    void fifthFailedLoginLocksFor15Minutes() {
        var u = user(Set.of(Role.DENTIST), Set.of());
        var t = Instant.parse("2026-12-21T10:00:00Z");
        for (int i = 0; i < 4; i++) u.recordFailedLogin(t);
        assertThat(u.isLockedAt(t)).isFalse();
        u.recordFailedLogin(t);
        assertThat(u.isLockedAt(t.plusSeconds(14 * 60))).isTrue();
        assertThat(u.isLockedAt(t.plusSeconds(15 * 60))).isFalse();
    }

    @Test
    void successfulLoginResetsFailedCount() {
        var u = user(Set.of(Role.DENTIST), Set.of());
        var t = Instant.parse("2026-12-21T10:00:00Z");
        for (int i = 0; i < 4; i++) u.recordFailedLogin(t);
        u.recordSuccessfulLogin();
        for (int i = 0; i < 4; i++) u.recordFailedLogin(t);
        assertThat(u.isLockedAt(t)).isFalse();
    }

    @Test
    void unlockClearsLockAndCount() {
        var u = user(Set.of(Role.DENTIST), Set.of());
        var t = Instant.parse("2026-12-21T10:00:00Z");
        for (int i = 0; i < 5; i++) u.recordFailedLogin(t);
        u.unlock();
        assertThat(u.isLockedAt(t)).isFalse();
        u.recordFailedLogin(t);
        assertThat(u.isLockedAt(t)).isFalse();
    }
}
