package com.dentistry.identity;

/**
 * Who may do what, in one place, for {@code @PreAuthorize}. It says the same as {@code core/auth/access.ts} in the
 * Angular app. That one only hides buttons; this one is the real check.
 *
 * <p>Rights that depend on whose record it is are checked in the services. So the hours of the staff (staffHours in
 * access.ts) are in BookingRights in scheduling.
 *
 * <p>An admin passes all of them: they hold every permission, and ADMIN is in every list of roles.
 */
public final class Access {

    public static final String ADMIN = "hasRole('ADMIN')";
    public static final String DENTIST = "hasAnyRole('ADMIN', 'DENTIST')";
    /** Receptionists book for every dentist, a dentist only for themselves. The service checks whose booking it is. */
    public static final String BOOK = "hasAnyRole('ADMIN', 'RECEPTIONIST', 'DENTIST')";
    public static final String EDIT_PATIENTS = "hasAnyRole('ADMIN', 'RECEPTIONIST', 'DENTIST')";
    public static final String VISIT_STEPS = "hasAnyRole('ADMIN', 'DENTIST', 'RECEPTIONIST', 'ASSISTANT')";
    public static final String TAKE_PAYMENTS = "hasAnyRole('ADMIN', 'RECEPTIONIST')";
    public static final String SUPPLIES = "hasAnyRole('ADMIN', 'DENTIST', 'ASSISTANT')";
    public static final String FINANCE = "hasAuthority('FINANCE_VIEW')";
    public static final String PAYROLL = "hasAuthority('PAYROLL_MANAGE')";
    public static final String PRICE_LIST = "hasAuthority('PRICE_LIST_MANAGE')";

    private Access() {}
}
