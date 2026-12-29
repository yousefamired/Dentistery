package com.dentistry.billing.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.dentistry.Answer;
import com.dentistry.VisitApiTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** A wrong receipt is cancelled with a reason, never deleted, and a new one is issued. */
class ReceiptCancelIntegrationTest extends VisitApiTest {

    private long paidBySara() {
        return paid(sara, finished(omar, mona, filling)).id();
    }

    private Answer open(long receipt) {
        return get(sara, "/api/receipts/" + receipt).ok();
    }

    // ----- who and when -----

    @Test
    void whoeverTookTheMoneyCancelsUntilMidnight() {
        clock.set(MONDAY + "T00:30"); // in UTC this is still Sunday
        long early = paidBySara();
        long late = paidBySara();

        clock.set(MONDAY + "T23:59");
        cancel(sara, early).ok();

        clock.set(TUESDAY + "T00:00"); // in UTC this is still Monday
        cancel(sara, late).refused(403, "forbidden");
        assertThat(open(late).<String>at("$.status")).isEqualTo("PAID");
    }

    @Test
    void nobodyElseCancelsWithoutFinanceView() {
        long receipt = paidBySara();
        for (Person who : List.of(heba, mona, karim)) cancel(who, receipt).refused(403, "forbidden");
        cancel(null, receipt).refused(401, "not_authenticated");
    }

    @Test
    void peopleWhoSeeTheFinancesCancelAnyReceiptOnAnyDay() {
        long first = paidBySara();
        long second = paidBySara();
        clock.set("2027-03-04T09:00");
        cancel(youssef, first).ok();
        cancel(ahmed, second).ok();
    }

    // ----- how -----

    @Test
    void cancellingNeedsAReason() {
        String url = "/api/receipts/" + paidBySara() + "/cancel";
        post(sara, url, Map.of("reason", " ")).refused(400, "validation_failed");
        post(sara, url, Map.of()).refused(400, "validation_failed");
        post(sara, url, Map.of("reason", "x".repeat(501))).refused(400, "validation_failed");

        Answer cancelled = post(sara, url, Map.of("reason", "  wrong patient ")).ok();
        assertThat(cancelled.<String>at("$.cancelReason")).isEqualTo("wrong patient");
    }

    @Test
    void onlyAPaidReceiptCanBeCancelled() {
        long visit = finished(omar, mona, filling);
        long receipt = draft(sara, visit).ok().id();
        cancel(sara, receipt).refused(409, "receipt_locked");
        paid(sara, visit);
        cancel(sara, receipt).ok();
        cancel(sara, receipt).refused(409, "receipt_locked");
        cancel(ahmed, receipt).refused(409, "receipt_locked");
        cancel(sara, 999).refused(404, "not_found");
    }

    @Test
    void aReceiptIsCancelledOnlyOnceEvenByTwoPeopleTogether() {
        long receipt = paidBySara();
        tokenOf(sara);
        tokenOf(ahmed);

        List<Answer> answers = together(List.of(() -> cancel(sara, receipt), () -> cancel(ahmed, receipt)));

        assertThat(answers.stream().map(Answer::status)).containsExactlyInAnyOrder(200, 409);
        assertThat(get(ahmed, "/api/audit?type=RECEIPT&recordId=" + receipt).<List<?>>at("$")).hasSize(2);
    }

    // ----- after it -----

    @Test
    void theVisitCanBeBilledAgainAndTheOldReceiptStaysAsItWas() {
        long visit = inTreatment(omar, mona);
        long treatment = treat(visit, filling, "36");
        Answer old = paid(sara, visit);
        cancel(sara, old.id()).ok();

        put(karim, "/api/treatments/" + treatment, treatment(rootCanal, "37", "")).ok();
        Answer second = paid(sara, visit);

        assertThat(second.id()).isNotEqualTo(old.id());
        assertThat(second.<String>at("$.number")).isEqualTo("00002");
        assertThat(second.number("$.total")).isEqualByComparingTo("1500");

        Answer kept = open(old.id());
        assertThat(kept.<String>at("$.status")).isEqualTo("CANCELLED");
        for (String same : List.of("number", "lines", "total", "method", "issuedAt", "issuedByName")) {
            assertThat(kept.<Object>at("$." + same)).as(same).isEqualTo(old.at("$." + same));
        }
    }

    @Test
    void theNewDraftStartsFromTheUsualPrices() {
        long visit = finished(omar, mona, filling);
        Answer draft = draft(sara, visit).ok();
        put(sara, "/api/receipts/" + draft.id(), Map.of(
                "lines", List.of(Map.of("id", draft.at("$.lines[0].id"), "price", 5)),
                "discountType", "PERCENT", "discountValue", 10, "taxRatePercent", 14)).ok();
        cancel(sara, paid(sara, visit).id()).ok();

        Answer fresh = draft(sara, visit).ok();
        assertThat(fresh.<String>at("$.discountType")).isEqualTo("NONE");
        assertThat(fresh.number("$.total")).isEqualByComparingTo("500");
    }

    @Test
    void theHistorySaysWhoPaidAndWhoCancelled() {
        long receipt = paidBySara();
        cancel(youssef, receipt).ok();

        Answer changes = get(ahmed, "/api/audit?type=RECEIPT&recordId=" + receipt).ok();
        assertThat(changes.<List<String>>at("$[*].changedByName")).containsExactly("Youssef", "Sara");
        assertThat(changes.<Map<String, Object>>at("$[0].before"))
                .containsEntry("status", "PAID").containsEntry("cancelReason", null).hasSize(2);
        assertThat(changes.<Map<String, Object>>at("$[0].after"))
                .containsOnly(Map.entry("status", "CANCELLED"), Map.entry("cancelReason", "wrong patient"));
        assertThat(changes.<Map<String, Object>>at("$[1].after"))
                .containsEntry("status", "PAID").containsEntry("number", "00001").containsEntry("method", "CASH");
        get(youssef, "/api/audit?type=RECEIPT&recordId=" + receipt).refused(403, "forbidden");
    }
}
