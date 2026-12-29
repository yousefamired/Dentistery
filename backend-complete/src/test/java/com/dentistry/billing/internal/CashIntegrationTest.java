package com.dentistry.billing.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.dentistry.Answer;
import com.dentistry.VisitApiTest;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** What one person collected on one day. */
class CashIntegrationTest extends VisitApiTest {

    private Answer cash(Person who, String date) {
        return get(who, "/api/cash/mine?date=" + date);
    }

    private Answer payNow(Person who, long service, String method) {
        return pay(who, draft(who, finished(omar, mona, service)).ok(), method).ok();
    }

    private void assertTotals(Person who, String date, String cash, String card) {
        Answer day = cash(who, date).ok();
        assertThat(day.number("$.cashTotal")).as("cash of " + date).isEqualByComparingTo(cash);
        assertThat(day.number("$.cardTotal")).as("card of " + date).isEqualByComparingTo(card);
    }

    @Test
    void everybodySeesOnlyWhatTheyCollectedThemselves() {
        payNow(sara, filling, "CASH");
        payNow(sara, rootCanal, "CASH");
        payNow(sara, filling, "CARD");
        payNow(heba, filling, "CASH");
        draft(sara, finished(omar, mona, filling)).ok(); // nobody has paid this one

        assertTotals(sara, MONDAY, "2000", "500");
        assertTotals(heba, MONDAY, "500", "0");
        assertTotals(ahmed, MONDAY, "0", "0");
        assertTotals(sara, TUESDAY, "0", "0");
    }

    @Test
    void thePaymentsAreInTheOrderOfTheDay() {
        Answer first = payNow(sara, filling, "CARD");
        clock.set(MONDAY + "T17:45");
        payNow(sara, rootCanal, "CASH");

        Answer day = cash(sara, MONDAY).ok();
        assertThat(day.<String>at("$.date")).isEqualTo(MONDAY);
        assertThat(day.<List<String>>at("$.payments[*].receiptNumber")).containsExactly("00001", "00002");
        assertThat(day.<Map<String, Object>>at("$.payments[0]")).containsOnly(
                Map.entry("receiptId", (int) first.id()), Map.entry("receiptNumber", "00001"),
                Map.entry("patientName", "Omar"), Map.entry("amount", 500.0), Map.entry("method", "CARD"),
                Map.entry("receivedAt", "2027-01-04T07:00:00Z"), Map.entry("cancelled", false));
    }

    @Test
    void aCancelledReceiptIsShownButNotCounted() {
        long wrong = payNow(sara, filling, "CASH").id();
        payNow(sara, rootCanal, "CASH");
        clock.set(TUESDAY + "T09:00");
        cancel(youssef, wrong).ok();

        assertTotals(sara, MONDAY, "1500", "0");
        assertThat(cash(sara, MONDAY).<List<Boolean>>at("$.payments[*].cancelled")).containsExactly(true, false);
    }

    @Test
    void theDayEndsAtMidnightInTheClinic() {
        clock.set(MONDAY + "T00:00");
        payNow(sara, filling, "CASH");
        clock.set(MONDAY + "T23:59");
        clock.forward(Duration.ofSeconds(59));
        payNow(sara, filling, "CASH");
        clock.set(TUESDAY + "T00:00");
        payNow(sara, rootCanal, "CASH");

        assertTotals(sara, "2027-01-03", "0", "0");
        assertTotals(sara, MONDAY, "1000", "0");
        assertTotals(sara, TUESDAY, "1500", "0");
    }

    /** On Friday 30 April the clocks jump from 00:00 to 01:00, so that day has no midnight. */
    @Test
    void theDayOnWhichSummerTimeStarts() {
        clock.set("2027-04-29T23:59");
        payNow(sara, filling, "CASH");
        clock.forward(Duration.ofMinutes(1));
        payNow(sara, rootCanal, "CASH");

        assertTotals(sara, "2027-04-29", "500", "0");
        assertTotals(sara, "2027-04-30", "1500", "0");
    }

    /** On Thursday 28 October the clocks go back from 24:00 to 23:00, so its last hour comes twice. */
    @Test
    void theDayOnWhichSummerTimeEnds() {
        clock.set("2027-10-28T23:30");
        payNow(sara, filling, "CASH");
        clock.forward(Duration.ofHours(1));
        payNow(sara, filling, "CASH");
        clock.forward(Duration.ofMinutes(30));
        payNow(sara, rootCanal, "CASH");

        assertTotals(sara, "2027-10-28", "1000", "0");
        assertTotals(sara, "2027-10-29", "1500", "0");
    }

    @Test
    void onlyPeopleWhoTakePaymentsHaveACashDay() {
        for (Person who : List.of(mona, youssef, karim)) cash(who, MONDAY).refused(403, "forbidden");
        cash(null, MONDAY).refused(401, "not_authenticated");
        cash(sara, "today").refused(400, "validation_failed");
        get(sara, "/api/cash/mine").refused(400, "validation_failed");
    }
}
