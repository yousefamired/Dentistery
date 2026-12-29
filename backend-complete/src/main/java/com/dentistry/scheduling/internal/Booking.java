package com.dentistry.scheduling.internal;

import static com.dentistry.scheduling.BookingStatus.ARRIVED;
import static com.dentistry.scheduling.BookingStatus.CANCELLED;
import static com.dentistry.scheduling.BookingStatus.COMPLETED;
import static com.dentistry.scheduling.BookingStatus.CONFIRMED;
import static com.dentistry.scheduling.BookingStatus.IN_TREATMENT;
import static com.dentistry.scheduling.BookingStatus.NEEDS_RESCHEDULING;
import static com.dentistry.scheduling.BookingStatus.NO_SHOW;
import static com.dentistry.scheduling.BookingStatus.PENDING;
import static com.dentistry.scheduling.BookingStatus.REJECTED;

import com.dentistry.scheduling.BookingStatus;
import com.dentistry.scheduling.VisitInfo;
import com.dentistry.shared.IllegalMoveException;
import com.dentistry.shared.web.ApiException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Set;

/**
 * A booking, and later the visit it becomes. The status can only change through the methods below, and each of them
 * refuses a move that is not in docs/architecture/05-states.md.
 */
@Entity
@Table(name = "booking")
class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long patientId;
    @Column(name = "dentist_user_id")
    private Long dentistId;
    @Column(name = "catalog_item_id")
    private Long serviceId;

    /** The clinic's own time: 10:00 stays 10:00 when the clocks change. */
    private LocalDateTime startAt;
    private int plannedMinutes;

    @Enumerated(EnumType.STRING)
    private BookingStatus status;

    private Instant actualStart;
    private Instant actualEnd;
    private boolean lateCancellation;

    /** The time it takes on the calendar right now, or empty. The database refuses two that overlap. */
    private LocalDateTime heldFrom;
    private LocalDateTime heldUntil;

    private Instant lateWarnedAt;
    private Instant pendingWarnedAt;
    private Long createdBy;
    private Instant createdAt;

    protected Booking() {} // for JPA

    Booking(long patientId, long dentistId, long serviceId, LocalDateTime startAt, int plannedMinutes,
            BookingStatus status, long createdBy, Instant createdAt) {
        this.patientId = patientId;
        this.dentistId = dentistId;
        this.serviceId = serviceId;
        this.startAt = startAt;
        this.plannedMinutes = plannedMinutes;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
        become(status);
    }

    void accept() {
        requireStatus("accept", PENDING);
        become(CONFIRMED);
    }

    void reject() {
        requireStatus("reject", PENDING);
        become(REJECTED);
    }

    /** Only a confirmed booking can be cancelled too late: the others were not a promise yet. */
    void cancel(LocalDateTime now, int lateHours) {
        requireStatus("cancel", PENDING, CONFIRMED, NEEDS_RESCHEDULING);
        lateCancellation = status == CONFIRMED && now.plusHours(lateHours).isAfter(startAt);
        become(CANCELLED);
    }

    /** A pending booking stays pending. One that needed a new time has it now, so it is confirmed. */
    void moveTo(LocalDateTime newStart, int minutes) {
        requireMovable();
        startAt = newStart;
        plannedMinutes = minutes;
        pendingWarnedAt = null;
        become(status == NEEDS_RESCHEDULING ? CONFIRMED : status);
    }

    void requireMovable() {
        requireStatus("move", PENDING, CONFIRMED, NEEDS_RESCHEDULING);
    }

    void needNewTime() {
        requireStatus("reschedule", PENDING, CONFIRMED);
        become(NEEDS_RESCHEDULING);
    }

    void arrive(LocalDateTime now) {
        requireStatus("arrive", CONFIRMED);
        if (startAt.toLocalDate().isAfter(now.toLocalDate())) throw tooEarly();
        become(ARRIVED);
    }

    void noShow(LocalDateTime now) {
        requireStatus("no-show", CONFIRMED);
        if (startAt.isAfter(now)) throw tooEarly();
        become(NO_SHOW);
    }

    void start(Instant now) {
        requireStatus("start", ARRIVED);
        actualStart = now;
        become(IN_TREATMENT);
    }

    /** Frees the rest of its time at once. */
    void complete(Instant end) {
        requireStatus("complete", IN_TREATMENT);
        actualEnd = end.isBefore(actualStart) ? actualStart : end;
        become(COMPLETED);
    }

    void markLateWarned(Instant now) {
        lateWarnedAt = now;
    }

    void markPendingWarned(Instant now) {
        pendingWarnedAt = now;
    }

    LocalDateTime plannedEnd() {
        return startAt.plusMinutes(plannedMinutes);
    }

    /** The one place where the status changes, so the held time always follows it. */
    private void become(BookingStatus next) {
        status = next;
        heldFrom = next.holdsTime() ? startAt : null;
        heldUntil = next.holdsTime() ? plannedEnd() : null;
    }

    private void requireStatus(String move, BookingStatus... allowed) {
        if (!Set.of(allowed).contains(status)) throw new IllegalMoveException(status, move);
    }

    private static ApiException tooEarly() {
        return ApiException.conflict("too_early", "The time for that has not come yet");
    }

    VisitInfo toInfo() {
        return new VisitInfo(id, patientId, dentistId, serviceId, startAt, status, lateCancellation);
    }

    Long getId() { return id; }
    Long getPatientId() { return patientId; }
    Long getDentistId() { return dentistId; }
    Long getServiceId() { return serviceId; }
    LocalDateTime getStartAt() { return startAt; }
    int getPlannedMinutes() { return plannedMinutes; }
    BookingStatus getStatus() { return status; }
    Instant getActualStart() { return actualStart; }
    Instant getActualEnd() { return actualEnd; }
    boolean isLateCancellation() { return lateCancellation; }
    LocalDateTime getHeldFrom() { return heldFrom; }
    LocalDateTime getHeldUntil() { return heldUntil; }
    Long getCreatedBy() { return createdBy; }
}
