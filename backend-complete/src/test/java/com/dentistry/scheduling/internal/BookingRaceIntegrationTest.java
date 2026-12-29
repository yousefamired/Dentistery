package com.dentistry.scheduling.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.dentistry.Answer;
import com.dentistry.scheduling.BookingApiTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/** Two people who click in the same second. Only one of them may win, and the other must hear why. */
class BookingRaceIntegrationTest extends BookingApiTest {

    @Autowired TransactionTemplate transaction;
    @Autowired BookingRepository bookings;
    @Autowired BookingWatcher watcher;

    /** Now, so that the requests themselves meet and not the logins before them. */
    @BeforeEach
    void logIn() {
        for (Person who : List.of(boss, mona, sara)) tokenOf(who);
    }

    @RepeatedTest(5)
    void onlyOneGetsTheTime() throws Exception {
        onlyOneWins("slot_unavailable",
                () -> book(sara, mona, omar, at("10:00"), 30),
                () -> book(boss, mona, laila, at("10:15"), 30));
    }

    @RepeatedTest(5)
    void onlyOneDentistGetsThePatient() throws Exception {
        onlyOneWins("patient_busy",
                () -> book(sara, mona, omar, at("10:00"), 30),
                () -> book(boss, youssef, omar, at("10:15"), 30));
    }

    @RepeatedTest(5)
    void onlyOneBookingMovesToTheTime() throws Exception {
        long first = pending(mona, omar, at("10:00"));
        long second = pending(mona, laila, at("11:00"));
        onlyOneWins("slot_unavailable",
                () -> move(sara, first, at("12:00"), 30),
                () -> move(boss, second, at("12:00"), 30));
    }

    @RepeatedTest(5)
    void aBookingGetsOneAnswer() throws Exception {
        long id = pending(mona, omar, at("10:00"));
        onlyOneWins("illegal_move", () -> press(mona, "accept", id), () -> press(boss, "reject", id));
        assertThat(bellOf(sara).<List<String>>at("$[*].type")).hasSize(1);
    }

    @RepeatedTest(5)
    void onlyOnePatientGetsTheChair() throws Exception {
        long first = confirmed(mona, omar, at("10:00"));
        long second = confirmed(mona, laila, at("10:30"));
        press(sara, "arrive", first).ok();
        press(sara, "arrive", second).ok();
        onlyOneWins("dentist_busy", () -> press(mona, "start", first), () -> press(sara, "start", second));
    }

    // ----- one of them is stopped just before its commit, so the other surely meets it -----

    @Test
    void aBookingWaitsForAnotherOneThatIsBeingSaved() throws Exception {
        Answer answer = whileOpen(() -> {
            bookings.lockDentist(mona.id());
            insertBooking(mona, laila);
        }, () -> book(sara, mona, omar, at("10:00"), 30));
        answer.refused(409, "slot_unavailable");
    }

    /** The other dentist's lock doesn't help here. This is what the constraint in the database is for. */
    @Test
    void theDatabaseRefusesASecondDentistForThePatient() throws Exception {
        whileOpen(() -> insertBooking(youssef, omar), () -> book(sara, mona, omar, at("10:00"), 30))
                .refused(409, "patient_busy");
    }

    @Test
    void theDatabaseRefusesASecondDentistForAPatientWhoMoves() throws Exception {
        long id = pending(mona, omar, at("12:00"));
        whileOpen(() -> insertBooking(youssef, omar), () -> move(sara, id, at("10:00"), 30)).refused(409, "patient_busy");
        assertThat(open(id).<String>at("$.start")).isEqualTo("2027-01-04T12:00");
    }

    @Test
    void aBookingSeesHoursThatAreBeingChanged() throws Exception {
        whileOpen(this::monaTakesMondayOff, () -> book(sara, mona, omar, at("10:00"), 30)).refused(409, "outside_hours");
    }

    @Test
    void aMoveSeesHoursThatAreBeingChanged() throws Exception {
        long id = pending(mona, omar, TUESDAY + "T10:00");
        whileOpen(this::monaTakesMondayOff, () -> move(sara, id, at("10:00"), 30)).refused(409, "outside_hours");
    }

    @Test
    void anAnswerComesTooLateWhenTheHoursAreBeingChanged() throws Exception {
        long id = pending(mona, omar, at("10:00"));
        whileOpen(() -> setStatus(id, "NEEDS_RESCHEDULING"), () -> press(mona, "accept", id)).refused(409, "illegal_move");
        assertThat(statusOf(id)).isEqualTo("NEEDS_RESCHEDULING");
    }

    @Test
    void aChangeOfHoursSeesABookingThatIsBeingSaved() throws Exception {
        Answer change = whileOpen(() -> {
            bookings.lockDentist(mona.id());
            insertBooking(mona, omar);
        }, () -> put(mona, "/api/schedules/" + mona.id() + "/exceptions/" + MONDAY, Map.of("hours", List.of())));
        assertThat(change.ok().<List<String>>at("$.clashes[*].patientName")).containsExactly("Omar Hassan");
    }

    /**
     * Both lock several bookings. If one began with the first and the other with the last, each would wait for the
     * other, and PostgreSQL would stop one of them with an error.
     */
    @Test
    void theWatcherAndAChangeOfHoursLockInTheSameOrder() throws Exception {
        long later = pending(mona, omar, at("10:30"));
        long earlier = pending(mona, laila, at("10:00"));
        String lock = "select id from booking where id = ? for update";
        try (var pool = Executors.newSingleThreadExecutor()) {
            Future<?> look = transaction.execute(changeOfHours -> {
                jdbc.queryForObject(lock, Long.class, earlier);
                var started = pool.submit(watcher::look);
                await().until(this::somebodyWaits);
                jdbc.queryForObject(lock, Long.class, later);
                return started;
            });
            look.get();
        }
        assertThat(bellOf(sara).<List<String>>at("$[*].type")).containsExactly("PENDING_TOO_LONG", "PENDING_TOO_LONG");
    }

    @Test
    void theWatcherDoesNotComplainAboutAnAnswerThatIsBeingSaved() throws Exception {
        long id = pending(mona, omar, at("10:00"));
        whileOpen(() -> setStatus(id, "CONFIRMED"), () -> {
            watcher.look();
            return null;
        });
        assertThat(bellOf(sara).<List<Object>>at("$")).isEmpty();
    }

    /** To see who comes next, the watcher reads bookings without a lock. It must not write those older values back. */
    @Test
    void theWatcherDoesNotUndoAMoveThatIsBeingSaved() throws Exception {
        long late = confirmed(mona, omar, at("10:00"));
        press(mona, "arrive", late).ok();
        press(mona, "start", late).ok();
        long moved = pending(mona, laila, at("11:00"));
        clock.set(at("10:31"));

        whileOpen(() -> jdbc.update("""
                update booking set start_at = '2027-01-04T11:30', held_from = '2027-01-04T11:30',
                                   held_until = '2027-01-04T12:00' where id = ?""", moved), () -> {
            watcher.look();
            return null;
        });

        assertThat(open(moved).<String>at("$.start")).isEqualTo("2027-01-04T11:30");
        assertThat(bellOf(sara).<List<String>>at("$[?(@.type == 'PENDING_TOO_LONG')].params.start"))
                .containsExactly("2027-01-04T11:30");
    }

    // ----- helpers -----

    private void onlyOneWins(String code, Callable<Answer> first, Callable<Answer> second) throws Exception {
        try (var pool = Executors.newFixedThreadPool(2)) {
            var answers = new ArrayList<Answer>();
            for (var sent : pool.invokeAll(List.of(first, second))) answers.add(sent.get());
            assertThat(answers).as("winners").filteredOn(a -> a.status() < 300).hasSize(1);
            answers.stream().filter(a -> a.status() >= 300).forEach(a -> a.refused(409, code));
        }
    }

    /** Sends the request while the change is made but not committed, and commits once the request waits for it. */
    private Answer whileOpen(Runnable change, Callable<Answer> request) throws Exception {
        try (var pool = Executors.newSingleThreadExecutor()) {
            Future<Answer> answer = transaction.execute(open -> {
                change.run();
                var sent = pool.submit(request);
                await().until(this::somebodyWaits);
                return sent;
            });
            return answer.get();
        }
    }

    /** Awaitility asks on a thread of its own, so this doesn't happen inside the open transaction. */
    private boolean somebodyWaits() {
        return jdbc.queryForObject("""
                select count(*) from pg_stat_activity
                where datname = current_database() and wait_event_type = 'Lock'""", Long.class) > 0;
    }

    private void insertBooking(Person dentist, long patient) {
        jdbc.update("""
                insert into booking (patient_id, dentist_user_id, catalog_item_id, start_at, planned_minutes, status,
                                     held_from, held_until, created_by, created_at)
                values (?, ?, ?, '2027-01-04T10:00', 30, 'CONFIRMED', '2027-01-04T10:00', '2027-01-04T10:30', ?, now())""",
                patient, dentist.id(), filling, sara.id());
    }

    private void setStatus(long booking, String status) {
        jdbc.update("update booking set status = ? where id = ?", status, booking);
    }

    private void monaTakesMondayOff() {
        bookings.lockDentist(mona.id());
        jdbc.update("insert into schedule_exception (user_id, date) values (?, '2027-01-04')", mona.id());
    }
}
