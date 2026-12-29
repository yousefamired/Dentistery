package com.dentistry.reporting.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.dentistry.Answer;
import com.dentistry.VisitApiTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** A dentist's own month. */
class ActivityIntegrationTest extends VisitApiTest {

    private Answer activity(Person who, String month) {
        return get(who, "/api/reports/my-activity?month=" + month);
    }

    private void assertPatients(Person dentist, String month, int newOnes, int returning) {
        Answer activity = activity(dentist, month).ok();
        assertThat(activity.<Integer>at("$.newPatients")).as("new in " + month).isEqualTo(newOnes);
        assertThat(activity.<Integer>at("$.returningPatients")).as("returning in " + month).isEqualTo(returning);
    }

    @Test
    void itCountsWhatBecameOfTheDentistsOwnBookings() {
        finished(omar, mona, filling);
        finished(omar, mona, filling);
        become(arrived(omar, mona), "CANCELLED");
        become(arrived(omar, mona), "NO_SHOW");
        become(arrived(omar, mona), "REJECTED");
        finished(omar, youssef, filling);
        inTreatment(omar, mona);

        Answer activity = activity(mona, "2027-01").ok();

        assertThat(activity.<String>at("$.month")).isEqualTo("2027-01");
        assertThat(activity.<Integer>at("$.completed")).isEqualTo(2);
        assertThat(activity.<Integer>at("$.cancelled")).isEqualTo(1);
        assertThat(activity.<Integer>at("$.noShow")).isEqualTo(1);
    }

    @Test
    void aMonthIsFromItsFirstToItsLastMinuteInTheClinic() {
        clock.set("2027-01-31T23:59");
        finished(omar, mona, filling);
        clock.set("2027-02-01T00:00"); // in UTC this is still January
        finished(omar, mona, filling, filling);

        assertThat(activity(mona, "2027-01").<Integer>at("$.completed")).isEqualTo(1);
        assertThat(activity(mona, "2027-01").<Integer>at("$.treatments[0].count")).isEqualTo(1);
        assertThat(activity(mona, "2027-02").<Integer>at("$.completed")).isEqualTo(1);
        assertThat(activity(mona, "2027-02").<Integer>at("$.treatments[0].count")).isEqualTo(2);
    }

    @Test
    void aPatientIsNewUntilTheMonthAfterTheirFirstFinishedVisit() {
        long nadia = patient("Nadia");
        finished(omar, mona, filling);
        finished(omar, mona, filling);
        finished(nadia, youssef, filling);
        assertPatients(mona, "2027-01", 1, 0);

        clock.set("2027-02-10T09:00");
        finished(omar, mona, filling);
        finished(nadia, mona, filling); // known to the clinic, although new to Mona
        finished(patient("Laila"), mona, filling);
        assertPatients(mona, "2027-02", 1, 2);
        assertPatients(mona, "2027-01", 1, 0);
    }

    @Test
    void aVisitThatNeverHappenedDoesNotMakeAPatientKnown() {
        become(arrived(omar, mona), "NO_SHOW");
        assertPatients(mona, "2027-01", 0, 0);
        clock.set("2027-02-10T09:00");
        finished(omar, mona, filling);
        assertPatients(mona, "2027-02", 1, 0);
    }

    @Test
    void treatmentsAreCountedByTypeAndTheMostFrequentComesFirst() {
        finished(omar, mona, rootCanal, filling);
        finished(omar, mona, filling, filling);
        finished(omar, youssef, rootCanal, rootCanal, rootCanal);
        treat(inTreatment(omar, mona), rootCanal, null); // not finished yet

        assertThat(activity(mona, "2027-01").ok().<List<Map<String, Object>>>at("$.treatments")).containsExactly(
                Map.of("service", Map.of("nameAr", "خدمة Filling", "nameEn", "Filling"), "count", 3),
                Map.of("service", Map.of("nameAr", "خدمة Root canal", "nameEn", "Root canal"), "count", 1));
    }

    @Test
    void theMoneyIsLeftOutWithoutFinanceView() {
        paid(sara, finished(omar, mona, filling));
        paid(sara, finished(omar, youssef, filling));

        assertThat(activity(mona, "2027-01").ok().<Map<String, Object>>at("$")).doesNotContainKey("revenue");
        assertThat(activity(youssef, "2027-01").ok().number("$.revenue")).isEqualByComparingTo("500");
        assertThat(activity(ahmed, "2027-01").ok().number("$.revenue")).isEqualByComparingTo("0");
    }

    @Test
    void theMoneyIsWhatWasPaidThisMonthForTheirOwnVisits() {
        long visit = finished(omar, youssef, rootCanal);
        paid(sara, finished(omar, youssef, filling));
        long wrong = paid(sara, finished(omar, youssef, filling)).id();
        cancel(sara, wrong).ok();
        paid(sara, finished(omar, mona, rootCanal));
        clock.set("2027-02-01T00:00");
        paid(sara, visit);

        assertThat(activity(youssef, "2027-01").number("$.revenue")).isEqualByComparingTo("500");
        assertThat(activity(youssef, "2027-02").number("$.revenue")).isEqualByComparingTo("1500");
    }

    @Test
    void anEmptyMonthIsAllZeros() {
        Answer activity = activity(youssef, "2026-05").ok();
        for (String count : List.of("completed", "cancelled", "noShow", "newPatients", "returningPatients")) {
            assertThat(activity.<Integer>at("$." + count)).as(count).isZero();
        }
        assertThat(activity.<List<?>>at("$.treatments")).isEmpty();
        assertThat(activity.number("$.revenue")).isEqualByComparingTo("0");
    }

    @Test
    void onlyDentistsHaveAnActivityPage() {
        for (Person who : List.of(sara, karim)) activity(who, "2027-01").refused(403, "forbidden");
        activity(null, "2027-01").refused(401, "not_authenticated");
        activity(mona, "January").refused(400, "validation_failed");
        get(mona, "/api/reports/my-activity").refused(400, "validation_failed");
    }
}
