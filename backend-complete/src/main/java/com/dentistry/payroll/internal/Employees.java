package com.dentistry.payroll.internal;

import com.dentistry.identity.Role;
import com.dentistry.identity.StaffMember;

/** Whose salary is handled here: receptionists and assistants. Dentists are paid outside the app. */
final class Employees {

    private Employees() {}

    static boolean isEmployee(StaffMember person) {
        return person.active() && !person.hasRole(Role.DENTIST)
                && (person.hasRole(Role.RECEPTIONIST) || person.hasRole(Role.ASSISTANT));
    }
}
