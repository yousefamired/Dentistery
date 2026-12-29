package com.dentistry.scheduling.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.dentistry.Answer;
import com.dentistry.ApiTest;
import com.dentistry.identity.Role;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;

/** A small clinic for the tests about working hours. The dentist has no hours until a test sets them. */
abstract class HoursApiTest extends ApiTest {

    static final String NEXT_MONDAY = "2027-01-11";

    Person admin;
    Person dentist;
    Person receptionist;
    long service;

    @BeforeEach
    void openClinic() {
        admin = person("boss", Role.ADMIN);
        dentist = person("ahmed", Role.DENTIST);
        receptionist = person("sara", Role.RECEPTIONIST);
        service = post(admin, "/api/services", Map.of("nameAr", "كشف", "nameEn", "Check-up", "defaultPrice", 200,
                "defaultMinutes", 30, "active", true)).ok().id();
    }

    /** Such as hours("10:00-14:00", "16:00-21:00"), the way it travels. */
    static List<Map<String, String>> hours(String... periods) {
        return Stream.of(periods).map(p -> Map.of("from", p.substring(0, 5), "to", p.substring(6))).toList();
    }

    // ----- changing hours -----

    Answer changeWeek(Person who, Person whose, String from, Map<String, ?> week, boolean dryRun) {
        return put(who, "/api/schedules/" + whose.id() + "/weekly?dryRun=" + dryRun,
                Map.of("effectiveFrom", from, "week", week));
    }

    Answer changeDay(Person who, Person whose, String date, List<?> hours, boolean dryRun) {
        return put(who, "/api/schedules/" + whose.id() + "/exceptions/" + date + "?dryRun=" + dryRun,
                Map.of("hours", hours));
    }

    Answer clearDay(Person who, Person whose, String date, boolean dryRun) {
        return delete(who, "/api/schedules/" + whose.id() + "/exceptions/" + date + "?dryRun=" + dryRun);
    }

    /** The normal week from today on, with these hours every Monday and no others. */
    void worksOnMondays(Person whose, String... periods) {
        changeWeek(admin, whose, MONDAY, Map.of("MONDAY", hours(periods)), false).ok();
    }

    // ----- bookings -----

    /** For a patient of its own, so two of them never clash because of the patient. */
    long book(Person whose, String start, int minutes) {
        long patient = post(receptionist, "/api/patients", Map.of("fullName", "Omar", "phone", "0100")).ok().id();
        return post(receptionist, "/api/bookings", Map.of("patientId", patient, "dentistId", whose.id(),
                "serviceId", service, "start", start, "minutes", minutes)).ok().id();
    }

    String statusOf(long booking) {
        return get(admin, "/api/bookings/" + booking).ok().at("$.status");
    }

    static List<Long> ids(Answer answer, String path) {
        return answer.<List<Number>>at(path).stream().map(Number::longValue).toList();
    }

    static void assertClashes(Answer change, Long... bookings) {
        assertThat(ids(change.ok(), "$.clashes[*].id")).containsExactly(bookings);
    }
}
