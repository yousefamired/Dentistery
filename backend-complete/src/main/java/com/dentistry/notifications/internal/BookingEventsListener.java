package com.dentistry.notifications.internal;

import com.dentistry.identity.Role;
import com.dentistry.identity.UserDirectory;
import com.dentistry.patients.PatientDirectory;
import com.dentistry.scheduling.BookingAccepted;
import com.dentistry.scheduling.BookingPending;
import com.dentistry.scheduling.BookingRejected;
import com.dentistry.scheduling.NeedsRescheduling;
import com.dentistry.scheduling.PendingTooLong;
import com.dentistry.scheduling.RunningLate;
import com.dentistry.scheduling.VisitInfo;
import com.dentistry.shared.web.JsonTimes;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Hears what happened to bookings and decides who should know.
 *
 * <p>{@code @ApplicationModuleListener} means three things: it runs after the booking is saved, on another thread, in
 * a transaction of its own. So a failed message can never undo a booking, and nobody waits for it. Until it is done,
 * the event stands in the table event_publication, so it is not lost if the server stops in between.
 */
@Component
class BookingEventsListener {

    private static final Set<Role> RECEPTION = Set.of(Role.RECEPTIONIST);

    private final NotificationService notifications;
    private final PatientDirectory patients;
    private final UserDirectory users;

    BookingEventsListener(NotificationService notifications, PatientDirectory patients, UserDirectory users) {
        this.notifications = notifications;
        this.patients = patients;
        this.users = users;
    }

    @ApplicationModuleListener
    void on(BookingPending event) {
        VisitInfo booking = event.booking();
        notifications.tell(List.of(booking.dentistId()), NotificationType.BOOKING_PENDING, params(booking));
    }

    @ApplicationModuleListener
    void on(BookingAccepted event) {
        notifications.tellRoles(RECEPTION, NotificationType.BOOKING_ACCEPTED, params(event.booking()));
    }

    @ApplicationModuleListener
    void on(BookingRejected event) {
        notifications.tellRoles(RECEPTION, NotificationType.BOOKING_REJECTED, params(event.booking()));
    }

    @ApplicationModuleListener
    void on(NeedsRescheduling event) {
        notifications.tellRoles(RECEPTION, NotificationType.NEEDS_RESCHEDULING, params(event.booking()));
    }

    @ApplicationModuleListener
    void on(PendingTooLong event) {
        notifications.tellRoles(RECEPTION, NotificationType.PENDING_TOO_LONG, params(event.booking()));
    }

    /** Also says who is waiting next, because that is the person to talk to. */
    @ApplicationModuleListener
    void on(RunningLate event) {
        var params = params(event.booking());
        boolean somebodyWaits = event.nextPatientId() != null;
        params.put("next", somebodyWaits ? patients.get(event.nextPatientId()).fullName() : "");
        params.put("nextStart", somebodyWaits ? event.nextStart().format(JsonTimes.DATE_TIME) : "");
        notifications.tellRoles(RECEPTION, NotificationType.RUNNING_LATE, params);
    }

    private Map<String, String> params(VisitInfo booking) {
        var params = new HashMap<String, String>();
        params.put("bookingId", String.valueOf(booking.bookingId()));
        params.put("patientId", String.valueOf(booking.patientId()));
        params.put("patient", patients.get(booking.patientId()).fullName());
        params.put("dentist", users.get(booking.dentistId()).fullName());
        params.put("start", booking.start().format(JsonTimes.DATE_TIME));
        return params;
    }
}
