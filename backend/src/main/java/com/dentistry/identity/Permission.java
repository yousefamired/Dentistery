package com.dentistry.identity;

/** An extra right granted per account, on top of its roles. Admins implicitly hold all of them. */
public enum Permission {
    FINANCE_VIEW(true),
    PAYROLL_MANAGE(true),
    PRICE_LIST_MANAGE(false),
    STAFF_SCHEDULE_MANAGE(false);

    private final boolean requiresDentistRole;

    Permission(boolean requiresDentistRole) {
        this.requiresDentistRole = requiresDentistRole;
    }

    /** Money and salary rights may only be given to dentists (spec §2). */
    public boolean requiresDentistRole() {
        return requiresDentistRole;
    }
}
