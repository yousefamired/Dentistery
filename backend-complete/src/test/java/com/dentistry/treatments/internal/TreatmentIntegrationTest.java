package com.dentistry.treatments.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.dentistry.Answer;
import com.dentistry.VisitApiTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TreatmentIntegrationTest extends VisitApiTest {

    private Answer add(Person who, long visit, Map<String, Object> treatment) {
        return post(who, "/api/visits/" + visit + "/treatments", treatment);
    }

    private Answer change(long treatment, Map<String, Object> to) {
        return put(karim, "/api/treatments/" + treatment, to);
    }

    private Answer remove(long treatment) {
        return delete(karim, "/api/treatments/" + treatment);
    }

    private Answer treatmentsOf(long visit) {
        return get(karim, "/api/visits/" + visit + "/treatments").ok();
    }

    private Answer changesOf(long visit) {
        return get(ahmed, "/api/audit?type=VISIT&recordId=" + visit).ok();
    }

    // ----- writing down -----

    @Test
    void everyRoleWritesDownTreatments() {
        long visit = inTreatment(omar, mona);
        for (Person who : List.of(ahmed, mona, sara, karim)) {
            assertThat(add(who, visit, treatment(filling, null, "")).ok().<String>at("$.recordedByName")).isEqualTo(who.fullName());
        }
        assertThat(treatmentsOf(visit).<List<String>>at("$[*].recordedByName")).containsExactly("Ahmed", "Mona", "Sara", "Karim");
    }

    @Test
    void theAnswerHasEverythingTheScreenShows() {
        long visit = inTreatment(omar, mona);

        Answer added = add(mona, visit, treatment(rootCanal, "36", "two canals")).ok();

        assertThat(added.<Map<String, Object>>at("$")).containsOnlyKeys(
                "id", "bookingId", "serviceId", "service", "tooth", "notes", "recordedByName");
        assertThat(added.number("$.bookingId")).isEqualByComparingTo("" + visit);
        assertThat(added.number("$.serviceId")).isEqualByComparingTo("" + rootCanal);
        assertThat(added.<Map<String, Object>>at("$.service")).containsOnly(
                Map.entry("nameAr", "خدمة Root canal"), Map.entry("nameEn", "Root canal"));
        assertThat(added.<String>at("$.tooth")).isEqualTo("36");
        assertThat(added.<String>at("$.notes")).isEqualTo("two canals");
        assertThat(treatmentsOf(visit).<Object>at("$[0]")).isEqualTo(added.at("$"));
    }

    @Test
    void workThatIsNotAboutOneToothHasNoNumber() {
        long visit = inTreatment(omar, mona);
        for (String tooth : new String[] {null, "", " "}) {
            assertThat(add(mona, visit, treatment(filling, tooth, "")).ok().<String>at("$.tooth")).isNull();
        }
    }

    @Test
    void aNumberThatIsNoToothIsRefused() {
        long visit = inTreatment(omar, mona);
        long good = treat(visit, filling, "85");

        add(mona, visit, treatment(filling, "86", "")).refused(400, "invalid_tooth");
        add(mona, visit, treatment(filling, "360", "")).refused(400, "invalid_tooth");
        change(good, treatment(filling, "19", "")).refused(400, "invalid_tooth");

        assertThat(treatmentsOf(visit).<List<String>>at("$[*].tooth")).containsExactly("85");
    }

    @Test
    void whatDoesNotExistIsNotFound() {
        long visit = inTreatment(omar, mona);
        long treatment = treat(visit, filling, null);

        add(mona, 999, treatment(filling, null, "")).refused(404, "not_found");
        add(mona, visit, treatment(999, null, "")).refused(404, "not_found");
        change(treatment, treatment(999, null, "")).refused(404, "not_found");
        change(999, treatment(filling, null, "")).refused(404, "not_found");
        remove(999).refused(404, "not_found");
    }

    @Test
    void aTreatmentNeedsAServiceAndNotesHaveALimit() {
        long visit = inTreatment(omar, mona);
        add(mona, visit, Map.of("tooth", "36")).refused(400, "validation_failed");
        add(mona, visit, treatment(filling, null, "x".repeat(2001))).refused(400, "validation_failed");
        add(mona, visit, treatment(filling, null, "x".repeat(2000))).ok();
        assertThat(add(mona, visit, Map.of("serviceId", filling)).ok().<String>at("$.notes")).isEmpty();
    }

    @Test
    void nobodyReadsOrWritesWithoutLoggingIn() {
        long visit = inTreatment(omar, mona);
        get(null, "/api/visits/" + visit + "/treatments").refused(401, "not_authenticated");
        add(null, visit, treatment(filling, null, "")).refused(401, "not_authenticated");
    }

    // ----- when -----

    @Test
    void treatmentsStartWithTheVisitAndMayBeAddedLater() {
        long visit = arrived(omar, mona);
        add(mona, visit, treatment(filling, null, "")).refused(409, "visit_not_started");

        post(sara, "/api/visits/" + visit + "/start").ok();
        add(mona, visit, treatment(filling, null, "")).ok();

        post(sara, "/api/visits/" + visit + "/complete").ok();
        clock.set(TUESDAY + "T10:00");
        add(mona, visit, treatment(rootCanal, null, "forgotten yesterday")).ok();
        assertThat(treatmentsOf(visit).<List<?>>at("$")).hasSize(2);
    }

    @ParameterizedTest
    @ValueSource(strings = {"PENDING", "CONFIRMED", "REJECTED", "NO_SHOW", "CANCELLED", "NEEDS_RESCHEDULING"})
    void aBookingThatNeverStartedHasNoTreatments(String status) {
        long visit = arrived(omar, mona);
        become(visit, status);
        add(mona, visit, treatment(filling, null, "")).refused(409, "visit_not_started");
    }

    // ----- paid -----

    @Test
    void aPaidVisitCannotChangeAnyMore() {
        long visit = inTreatment(omar, mona);
        long treatment = treat(visit, filling, "36");
        paid(sara, visit);

        add(mona, visit, treatment(filling, null, "")).refused(409, "visit_paid");
        change(treatment, treatment(rootCanal, "36", "")).refused(409, "visit_paid");
        change(treatment, treatment(filling, "37", "")).refused(409, "visit_paid");
        change(treatment, treatment(filling, null, "")).refused(409, "visit_paid");
        remove(treatment).refused(409, "visit_paid");

        assertThat(treatmentsOf(visit).<List<String>>at("$[*].tooth")).containsExactly("36");
    }

    @Test
    void notesMayStillChangeAfterPaying() {
        long visit = inTreatment(omar, mona);
        long treatment = treat(visit, filling, "36");
        paid(sara, visit);

        change(treatment, treatment(filling, "36", "came back with pain")).ok();

        assertThat(treatmentsOf(visit).<String>at("$[0].notes")).isEqualTo("came back with pain");
    }

    @Test
    void aDraftDoesNotLockTheTreatmentsAndACancelledReceiptFreesThem() {
        long visit = inTreatment(omar, mona);
        long treatment = treat(visit, filling, "36");
        draft(sara, visit).ok();
        change(treatment, treatment(filling, "37", "")).ok();

        long receipt = paid(sara, visit).id();
        remove(treatment).refused(409, "visit_paid");
        cancel(sara, receipt).ok();

        assertThat(remove(treatment).status()).isEqualTo(204);
        assertThat(treatmentsOf(visit).<List<?>>at("$")).isEmpty();
    }

    // ----- change history -----

    @Test
    void theHistoryKeepsATreatmentThatWasRemoved() {
        long visit = inTreatment(omar, mona);
        remove(treat(visit, filling, "36")).ok();

        Answer changes = changesOf(visit);
        assertThat(changes.<List<?>>at("$")).hasSize(2);
        assertThat(changes.<String>at("$[0].changedByName")).isEqualTo("Karim");
        assertThat(changes.<String>at("$[0].before.service.nameEn")).isEqualTo("Filling");
        assertThat(changes.<String>at("$[0].before.tooth")).isEqualTo("36");
        assertThat(changes.<Object>at("$[0].after")).isNull();
        assertThat(changes.<Object>at("$[1].before")).isNull();
        assertThat(changes.<String>at("$[1].after.tooth")).isEqualTo("36");
    }

    @Test
    void theHistorySaysWhatChangedAndAboutWhichTreatment() {
        long visit = inTreatment(omar, mona);
        long treatment = treat(visit, filling, "36");
        change(treatment, treatment(filling, "36", "deep")).ok();
        change(treatment, treatment(filling, "36", "deep")).ok(); // saved again without a change

        Answer changes = changesOf(visit);
        assertThat(changes.<List<?>>at("$")).hasSize(2);
        for (String side : List.of("before", "after")) {
            assertThat(changes.<Map<String, Object>>at("$[0]." + side)).containsOnlyKeys("service", "tooth", "notes");
        }
        assertThat(changes.<String>at("$[0].before.notes")).isEmpty();
        assertThat(changes.<String>at("$[0].after.notes")).isEqualTo("deep");
    }
}
