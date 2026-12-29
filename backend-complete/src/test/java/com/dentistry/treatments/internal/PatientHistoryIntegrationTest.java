package com.dentistry.treatments.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.dentistry.Answer;
import com.dentistry.VisitApiTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PatientHistoryIntegrationTest extends VisitApiTest {

    private Answer history(Person who, long patient) {
        return get(who, "/api/patients/" + patient + "/history");
    }

    @Test
    void visitsComeNewestFirstWithWhatWasDoneAndByWhom() {
        long first = finished(omar, mona, filling, rootCanal);
        clock.set(TUESDAY + "T10:15");
        long second = finished(omar, youssef);
        finished(patient("Nadia"), mona, filling);

        Answer history = history(sara, omar).ok();

        assertThat(history.<Map<String, Object>>at("$[0]")).containsOnlyKeys(
                "bookingId", "start", "status", "lateCancellation", "dentistName", "treatments", "receipt");
        assertThat(history.<List<Integer>>at("$[*].bookingId")).containsExactly((int) second, (int) first);
        assertThat(history.<List<String>>at("$[*].start")).containsExactly("2027-01-05T10:15", "2027-01-04T09:00");
        assertThat(history.<List<String>>at("$[*].dentistName")).containsExactly("Youssef", "Mona");
        assertThat(history.<List<?>>at("$[0].treatments")).isEmpty();
        assertThat(history.<List<String>>at("$[1].treatments[*].service.nameEn")).containsExactly("Filling", "Root canal");
        assertThat(history.<List<String>>at("$[1].treatments[*].recordedByName")).containsExactly("Karim", "Karim");
    }

    /** All roles may see the whole patient file. */
    @Test
    void everybodyReadsTheHistory() {
        finished(omar, mona, filling);
        for (Person who : List.of(ahmed, youssef, mona, sara, karim)) {
            assertThat(history(who, omar).ok().<List<?>>at("$")).hasSize(1);
        }
        history(null, omar).refused(401, "not_authenticated");
    }

    @Test
    void theHistoryNamesThePaidReceiptOnly() {
        long visit = finished(omar, mona, filling);
        assertThat(history(sara, omar).<Object>at("$[0].receipt")).isNull();

        draft(sara, visit).ok();
        assertThat(history(sara, omar).<Object>at("$[0].receipt")).as("a draft").isNull();

        long receipt = paid(sara, visit).id();
        assertThat(history(sara, omar).<Map<String, Object>>at("$[0].receipt"))
                .containsOnly(Map.entry("id", (int) receipt), Map.entry("number", "00001"));

        cancel(sara, receipt).ok();
        assertThat(history(sara, omar).<Object>at("$[0].receipt")).as("cancelled").isNull();
    }

    @Test
    void bookingsThatCameToNothingStayInTheHistory() {
        long visit = arrived(omar, mona);
        become(visit, "CANCELLED");
        jdbc.update("update booking set late_cancellation = true where id = ?", visit);

        Answer history = history(mona, omar).ok();
        assertThat(history.<String>at("$[0].status")).isEqualTo("CANCELLED");
        assertThat(history.<Boolean>at("$[0].lateCancellation")).isTrue();
    }

    @Test
    void aNewPatientHasNoHistoryAndAnUnknownOneIsNotFound() {
        assertThat(history(sara, omar).ok().<List<?>>at("$")).isEmpty();
        history(sara, 999).refused(404, "not_found");
    }
}
