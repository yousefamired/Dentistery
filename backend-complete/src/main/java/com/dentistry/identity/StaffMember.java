package com.dentistry.identity;

import java.util.Set;

/** The little that other modules need to know about a person who works here. */
public record StaffMember(long id, String fullName, Set<Role> roles, boolean active) {

    public boolean hasRole(Role role) {
        return roles.contains(role);
    }

    /** Somebody who can be booked: works here now, and is a dentist. */
    public boolean canBeBooked() {
        return active && hasRole(Role.DENTIST);
    }
}
