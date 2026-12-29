package com.dentistry.scheduling.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.dentistry.scheduling.BookingStatus;
import com.dentistry.shared.IllegalMoveException;
import java.time.Instant;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class BookingTest {

    static final LocalDateTime TEN = LocalDateTime.parse("2027-01-04T10:00");
    static final Instant NOW = Instant.parse("2027-01-04T08:00:00Z");

    @ParameterizedTest
    @EnumSource(names = {"PENDING", "CONFIRMED", "ARRIVED", "IN_TREATMENT"})
    void anActiveBookingHoldsItsPlannedTime(BookingStatus status) {
        Booking b = booking(status);
        assertThat(b.getHeldFrom()).isEqualTo(TEN);
        assertThat(b.getHeldUntil()).isEqualTo(TEN.plusMinutes(30));
    }

    @ParameterizedTest
    @EnumSource(names = {"REJECTED", "COMPLETED", "NO_SHOW", "CANCELLED", "NEEDS_RESCHEDULING"})
    void theOthersHoldNoTime(BookingStatus status) {
        assertThat(booking(status).getHeldFrom()).isNull();
        assertThat(booking(status).getHeldUntil()).isNull();
    }

    @Test
    void theHeldTimeFollowsEveryMove() {
        Booking b = booking(BookingStatus.PENDING);
        b.moveTo(TEN.plusHours(1), 45);
        assertThat(b.getHeldFrom()).isEqualTo(TEN.plusHours(1));
        assertThat(b.getHeldUntil()).isEqualTo(TEN.plusHours(1).plusMinutes(45));
        b.needNewTime();
        assertThat(b.getHeldFrom()).isNull();
        b.moveTo(TEN, 30);
        assertThat(b.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(b.getHeldFrom()).isEqualTo(TEN);
    }

    @Test
    void aVisitNeverEndsBeforeItStarted() {
        Booking b = booking(BookingStatus.ARRIVED);
        b.start(NOW);
        b.complete(NOW.minusSeconds(60));
        assertThat(b.getActualEnd()).isEqualTo(NOW);
    }

    @Test
    void aRefusedMoveChangesNothing() {
        Booking b = booking(BookingStatus.CANCELLED);
        assertThatThrownBy(b::accept).isInstanceOf(IllegalMoveException.class);
        assertThatThrownBy(() -> b.moveTo(TEN, 60)).isInstanceOf(IllegalMoveException.class);
        assertThat(b.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(b.getPlannedMinutes()).isEqualTo(30);
    }

    private static Booking booking(BookingStatus status) {
        return new Booking(1, 2, 3, TEN, 30, status, 4, NOW);
    }
}
