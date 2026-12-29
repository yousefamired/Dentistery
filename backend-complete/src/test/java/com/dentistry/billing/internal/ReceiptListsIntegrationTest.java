package com.dentistry.billing.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.dentistry.Answer;
import com.dentistry.VisitApiTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The lists: visits to collect money for, receipts of a period, and receipts of a patient. */
class ReceiptListsIntegrationTest extends VisitApiTest {

    private List<Integer> toCollect() {
        return get(sara, "/api/receipts/to-collect").ok().at("$[*].bookingId");
    }

    private Answer issued(Person who, String from, String to) {
        return get(who, "/api/receipts?from=" + from + "&to=" + to);
    }

    private List<String> numbers(String from, String to) {
        return issued(ahmed, from, to).ok().at("$[*].number");
    }

    // ----- to collect -----

    @Test
    void finishedVisitsWaitUntilTheyArePaid() {
        long visit = finished(omar, mona, filling);
        assertThat(toCollect()).containsExactly((int) visit);
        draft(sara, visit).ok();
        assertThat(toCollect()).as("a draft is not paid").containsExactly((int) visit);

        long receipt = paid(sara, visit).id();
        assertThat(toCollect()).isEmpty();

        cancel(sara, receipt).ok();
        assertThat(toCollect()).as("cancelled").containsExactly((int) visit);
    }

    @Test
    void visitsToCollectComeNewestFirstWithNames() {
        long first = finished(omar, mona, filling);
        clock.set(MONDAY + "T11:30");
        long second = finished(patient("Nadia"), youssef, filling);

        Answer list = get(sara, "/api/receipts/to-collect").ok();
        assertThat(list.<List<Map<String, Object>>>at("$")).containsExactly(
                Map.of("bookingId", (int) second, "patientName", "Nadia", "dentistName", "Youssef", "start", "2027-01-04T11:30"),
                Map.of("bookingId", (int) first, "patientName", "Omar", "dentistName", "Mona", "start", "2027-01-04T09:00"));
    }

    @Test
    void aVisitThatIsNotFinishedIsNotCollectedYet() {
        treat(inTreatment(omar, mona), filling, null);
        arrived(patient("Nadia"), youssef);
        assertThat(toCollect()).isEmpty();
    }

    @Test
    void theListLooksThirtyDaysBack() {
        clock.set(MONDAY + "T00:00");
        long visit = finished(omar, mona, filling);
        clock.set("2027-02-03T23:59");
        assertThat(toCollect()).containsExactly((int) visit);
        clock.set("2027-02-04T00:00");
        assertThat(toCollect()).isEmpty();
    }

    @Test
    void onlyPeopleWhoTakePaymentsSeeWhatIsToCollect() {
        get(ahmed, "/api/receipts/to-collect").ok();
        for (Person who : List.of(mona, youssef, karim)) get(who, "/api/receipts/to-collect").refused(403, "forbidden");
    }

    // ----- of a period -----

    @Test
    void theListHasPaidAndCancelledReceiptsNewestFirst() {
        paid(sara, finished(omar, mona, filling));
        clock.set(MONDAY + "T12:00");
        long wrong = paid(heba, finished(omar, youssef, filling)).id();
        cancel(heba, wrong).ok();
        draft(sara, finished(omar, mona, filling)).ok();

        Answer list = issued(youssef, MONDAY, MONDAY).ok();

        assertThat(list.<List<String>>at("$[*].number")).containsExactly("00002", "00001");
        assertThat(list.<List<String>>at("$[*].status")).containsExactly("CANCELLED", "PAID");
        assertThat(list.<List<String>>at("$[*].issuedByName")).containsExactly("Heba", "Sara");
        assertThat(list.number("$[0].lines[0].defaultPrice")).isEqualByComparingTo("500");
    }

    @Test
    void aReceiptBelongsToTheClinicsDayOnWhichItWasPaid() {
        long visit = finished(omar, mona, filling);
        clock.set(MONDAY + "T23:59");
        paid(sara, finished(omar, youssef, filling));
        clock.set(TUESDAY + "T00:00");
        paid(sara, visit);

        assertThat(numbers(MONDAY, MONDAY)).containsExactly("00001");
        assertThat(numbers(TUESDAY, TUESDAY)).containsExactly("00002");
        assertThat(numbers(MONDAY, TUESDAY)).containsExactly("00002", "00001");
        assertThat(numbers("2027-01-01", "2027-01-03")).isEmpty();
    }

    @Test
    void onlyPeopleWhoSeeTheFinancesListAllReceipts() {
        for (Person who : List.of(sara, mona, karim)) issued(who, MONDAY, MONDAY).refused(403, "forbidden");
        issued(null, MONDAY, MONDAY).refused(401, "not_authenticated");
        issued(ahmed, MONDAY, MONDAY).ok();
    }

    @Test
    void aPeriodNeedsTwoDaysInTheRightOrder() {
        issued(youssef, TUESDAY, MONDAY).refused(400, "validation_failed");
        issued(youssef, MONDAY, "soon").refused(400, "validation_failed");
        get(youssef, "/api/receipts?from=" + MONDAY).refused(400, "validation_failed");
    }

    // ----- of a patient -----

    @Test
    void thePatientsFileHasTheReceiptsWithoutDraftsNewestFirst() {
        long visit = finished(omar, mona, filling);
        cancel(sara, paid(sara, visit).id()).ok();
        paid(sara, visit);
        draft(sara, finished(omar, mona, filling)).ok();
        paid(sara, finished(patient("Nadia"), mona, filling));

        String url = "/api/patients/" + omar + "/receipts";
        for (Person who : List.of(sara, mona, karim)) {
            Answer file = get(who, url).ok();
            assertThat(file.<List<String>>at("$[*].number")).containsExactly("00002", "00001");
            assertThat(file.<List<String>>at("$[*].status")).containsExactly("PAID", "CANCELLED");
            assertThat(file.body()).doesNotContain("defaultPrice");
        }
        assertThat(get(youssef, url).ok().body()).contains("defaultPrice");
        get(sara, "/api/patients/999/receipts").refused(404, "not_found");
    }
}
