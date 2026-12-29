package com.dentistry.scheduling.internal;

import com.dentistry.identity.CurrentUser;
import com.dentistry.identity.CurrentUserProvider;
import com.dentistry.identity.Permission;
import com.dentistry.identity.Role;
import com.dentistry.identity.UserDirectory;
import com.dentistry.shared.web.ApiException;
import org.springframework.stereotype.Component;

/**
 * Rights that depend on whose booking or whose hours it is. {@code @PreAuthorize} on the controllers knows only who
 * is asking, so these are checked by the services.
 */
@Component
class BookingRights {

    private final CurrentUserProvider currentUser;
    private final UserDirectory users;

    BookingRights(CurrentUserProvider currentUser, UserDirectory users) {
        this.currentUser = currentUser;
        this.users = users;
    }

    CurrentUser me() {
        return currentUser.current();
    }

    boolean handlesAllDentists() {
        return me().hasRole(Role.ADMIN) || me().hasRole(Role.RECEPTIONIST);
    }

    /** Receptionists and the admin handle every dentist's bookings. A dentist handles only their own. */
    void requireBookingsOf(long dentistId) {
        boolean own = me().hasRole(Role.DENTIST) && me().id() == dentistId;
        if (!own && !handlesAllDentists()) throw ApiException.forbidden();
    }

    /** Only the dentist says yes or no. The admin can do it for them. */
    void requireAnswerOf(long dentistId) {
        if (me().id() != dentistId && !me().hasRole(Role.ADMIN)) throw ApiException.forbidden();
    }

    /** Dentists set their own hours. STAFF_SCHEDULE_MANAGE is for the shifts of everybody else. */
    void requireHoursOf(long userId) {
        var person = users.get(userId);
        boolean own = me().hasRole(Role.DENTIST) && me().id() == userId;
        boolean staff = me().hasPermission(Permission.STAFF_SCHEDULE_MANAGE) && !person.hasRole(Role.DENTIST);
        if (!own && !staff && !me().hasRole(Role.ADMIN)) throw ApiException.forbidden();
    }
}
