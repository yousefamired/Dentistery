package com.dentistry.billing.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.dentistry.Answer;
import com.dentistry.VisitApiTest;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** A receipt before it is paid: what is on it, and what may be changed. */
class ReceiptDraftIntegrationTest extends VisitApiTest {

    private static Map<String, Object> request(List<Map<String, Object>> lines, String type, Object discount, Object tax) {
        return Map.of("lines", lines, "discountType", type, "discountValue", discount, "taxRatePercent", tax);
    }

    /** The lines of this answer with these prices, in the same order. */
    private static List<Map<String, Object>> lines(Answer receipt, Object... prices) {
        List<Integer> ids = receipt.at("$.lines[*].id");
        List<Map<String, Object>> lines = new ArrayList<>();
        for (int i = 0; i < prices.length; i++) lines.add(Map.of("id", ids.get(i), "price", prices[i]));
        return lines;
    }

    private Answer edit(Person who, Answer receipt, Map<String, Object> request) {
        return put(who, "/api/receipts/" + receipt.id(), request);
    }

    private Answer changePrices(Person who, Answer receipt, Object... prices) {
        return edit(who, receipt, request(lines(receipt, prices), "NONE", 0, 0));
    }

    private Answer discount(Answer receipt, String type, Object value) {
        List<Object> prices = receipt.at("$.lines[*].price");
        return edit(sara, receipt, request(lines(receipt, prices.toArray()), type, value, 0));
    }

    private Answer open(Person who, Answer receipt) {
        return get(who, "/api/receipts/" + receipt.id()).ok();
    }

    private static void assertMoney(Answer answer, String path, String amount) {
        assertThat(answer.number(path)).as(path).isEqualByComparingTo(amount);
    }

    private static void assertPrices(Answer receipt, String... prices) {
        assertThat(receipt.<List<Object>>at("$.lines[*].price").stream().map(p -> new BigDecimal(p.toString())))
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactly(List.of(prices).stream().map(BigDecimal::new).toArray(BigDecimal[]::new));
    }

    // ----- opening -----

    @Test
    void aDraftIsFilledWithWhatWasDoneAtTheUsualPrices() {
        long visit = inTreatment(omar, mona);
        treat(visit, rootCanal, "36");
        treat(visit, filling, null);

        Answer draft = draft(sara, visit).ok();

        assertThat(draft.<Map<String, Object>>at("$")).containsOnlyKeys("id", "number", "bookingId", "patientId",
                "patientName", "dentistName", "status", "lines", "discountType", "discountValue", "taxRatePercent",
                "subtotal", "discountAmount", "taxAmount", "total", "method", "issuedById", "issuedByName", "issuedAt",
                "cancelReason");
        assertThat(draft.<String>at("$.status")).isEqualTo("DRAFT");
        assertThat(draft.<String>at("$.patientName")).isEqualTo("Omar");
        assertThat(draft.<String>at("$.dentistName")).isEqualTo("Mona");
        assertThat(draft.<String>at("$.discountType")).isEqualTo("NONE");
        for (String later : List.of("number", "method", "issuedById", "issuedByName", "issuedAt", "cancelReason")) {
            assertThat(draft.<Object>at("$." + later)).as(later).isNull();
        }
        assertThat(draft.<List<String>>at("$.lines[*].service.nameEn")).containsExactly("Root canal", "Filling");
        assertThat(draft.<List<String>>at("$.lines[*].tooth")).containsExactly("36", null);
        assertPrices(draft, "1500", "500");
        assertMoney(draft, "$.total", "2000");
    }

    @Test
    void aVisitThatIsStillGoingOnCanBePaid() {
        long visit = inTreatment(omar, mona);
        treat(visit, filling, null);
        assertMoney(draft(sara, visit).ok(), "$.total", "500");
    }

    @Test
    void openingItAgainShowsWhatWasAddedAndKeepsChangedPrices() {
        long visit = finished(omar, mona, rootCanal);
        Answer draft = draft(sara, visit).ok();
        changePrices(sara, draft, 1200).ok();
        treat(visit, filling, null);

        Answer again = draft(heba, visit).ok();

        assertThat(again.id()).isEqualTo(draft.id());
        assertThat(again.<Object>at("$.lines[0].id")).isEqualTo(draft.at("$.lines[0].id"));
        assertPrices(again, "1200", "500");
        assertMoney(again, "$.total", "1700");
        assertThat(open(ahmed, draft).<String>at("$.lines[0].priceChangedByName")).isEqualTo("Sara");
        assertThat(jdbc.queryForObject("select count(*) from receipt_line", Long.class)).isEqualTo(2);
    }

    @Test
    void aRemovedTreatmentLeavesTheReceiptAndAFixedDiscountShrinksWithIt() {
        long visit = inTreatment(omar, mona);
        long big = treat(visit, rootCanal, null);
        treat(visit, filling, null);
        discount(draft(sara, visit).ok(), "AMOUNT", 800).ok();

        delete(karim, "/api/treatments/" + big).ok();

        Answer again = draft(sara, visit).ok();
        assertPrices(again, "500");
        assertMoney(again, "$.discountValue", "500");
        assertMoney(again, "$.total", "0");
    }

    @Test
    void aCorrectedToothKeepsTheChangedPriceButAnotherServiceDoesNot() {
        long visit = inTreatment(omar, mona);
        long treatment = treat(visit, filling, "36");
        changePrices(sara, draft(sara, visit).ok(), 450).ok();

        put(karim, "/api/treatments/" + treatment, treatment(filling, "37", "")).ok();
        Answer corrected = draft(sara, visit).ok();
        assertThat(corrected.<String>at("$.lines[0].tooth")).isEqualTo("37");
        assertPrices(corrected, "450");

        put(karim, "/api/treatments/" + treatment, treatment(rootCanal, "37", "")).ok();
        assertPrices(draft(sara, visit).ok(), "1500");
    }

    @Test
    void aNewPriceListCountsOnlyForWhatIsNotOnTheReceiptYet() {
        long visit = finished(omar, mona, filling);
        draft(sara, visit).ok();
        changePrice(filling, "Filling", "600");
        treat(visit, filling, null);

        assertPrices(draft(sara, visit).ok(), "500", "600");
    }

    @Test
    void withoutTreatmentsThereIsNothingToBill() {
        long visit = inTreatment(omar, mona);
        draft(sara, visit).refused(409, "nothing_to_bill");

        long treatment = treat(visit, filling, null);
        Answer draft = draft(sara, visit).ok();
        delete(karim, "/api/treatments/" + treatment).ok();

        draft(sara, visit).refused(409, "nothing_to_bill");
        pay(sara, draft, "CASH").refused(409, "receipt_changed");
    }

    @Test
    void aReceiptNeedsAVisit() {
        draft(sara, 999).refused(404, "not_found");
        post(sara, "/api/receipts", "{}").refused(400, "validation_failed");
        get(sara, "/api/receipts/999").refused(404, "not_found");
    }

    @Test
    void twoPeopleWhoOpenTheSameVisitTogetherGetTheSameDraft() {
        long visit = finished(omar, mona, filling, rootCanal);
        tokenOf(sara);
        tokenOf(heba);

        var answers = together(List.of(() -> draft(sara, visit), () -> draft(heba, visit), () -> draft(sara, visit),
                () -> draft(heba, visit)));

        assertThat(answers).allSatisfy(Answer::ok);
        assertThat(answers.stream().map(Answer::id).distinct()).hasSize(1);
        assertThat(jdbc.queryForObject("select count(*) from receipt_line", Long.class)).isEqualTo(2);
    }

    // ----- who -----

    @Test
    void onlyReceptionistsAndTheAdminHandleReceipts() {
        long visit = finished(omar, mona, filling);
        Answer draft = draft(ahmed, visit).ok();
        for (Person who : List.of(mona, youssef, karim)) {
            draft(who, visit).refused(403, "forbidden");
            changePrices(who, draft, 1).refused(403, "forbidden");
            pay(who, draft, "CASH").refused(403, "forbidden");
        }
        changePrices(ahmed, draft, 400).ok();
        draft(null, visit).refused(401, "not_authenticated");
    }

    /** Receipts are part of the patient's file, but the usual price is something of the clinic. */
    @Test
    void everybodyReadsAReceiptButTheUsualPriceNeedsFinanceView() {
        Answer draft = draft(sara, finished(omar, mona, filling)).ok();
        changePrices(sara, draft, 450).ok();

        for (Person who : List.of(sara, mona, karim)) {
            Answer seen = open(who, draft);
            assertPrices(seen, "450");
            assertThat(seen.has("$.lines[0].defaultPrice")).as(who.fullName()).isFalse();
            assertThat(seen.has("$.lines[0].priceChangedByName")).as(who.fullName()).isFalse();
        }
        for (Person who : List.of(ahmed, youssef)) {
            Answer seen = open(who, draft);
            assertMoney(seen, "$.lines[0].defaultPrice", "500");
            assertThat(seen.<String>at("$.lines[0].priceChangedByName")).isEqualTo("Sara");
        }
    }

    @Test
    void theHiddenPriceIsNotInTheAnswerToAChangeEither() {
        Answer draft = draft(sara, finished(omar, mona, filling)).ok();
        assertThat(draft.body()).doesNotContain("defaultPrice");
        assertThat(changePrices(sara, draft, 450).ok().body()).doesNotContain("defaultPrice", "priceChangedBy");
    }

    // ----- changing -----

    @Test
    void theExampleOfTheDesign() {
        Answer draft = draft(sara, finished(omar, mona, rootCanal, filling)).ok();

        Answer saved = edit(sara, draft, request(lines(draft, 1500, 500), "PERCENT", 10, 14)).ok();

        for (Answer answer : List.of(saved, open(sara, draft))) {
            assertMoney(answer, "$.subtotal", "2000");
            assertMoney(answer, "$.discountAmount", "200");
            assertMoney(answer, "$.taxAmount", "252");
            assertMoney(answer, "$.total", "2052");
        }
    }

    @Test
    void aPercentageGoesUpToAHundred() {
        Answer draft = draft(sara, finished(omar, mona, filling)).ok();
        assertMoney(discount(draft, "PERCENT", 100).ok(), "$.total", "0");
        discount(draft, "PERCENT", "100.01").refused(400, "invalid_discount");
        discount(draft, "PERCENT", -1).refused(400, "invalid_discount");
    }

    @Test
    void anAmountGoesUpToTheSubtotal() {
        Answer draft = draft(sara, finished(omar, mona, filling)).ok();
        assertMoney(discount(draft, "AMOUNT", 500).ok(), "$.total", "0");
        discount(draft, "AMOUNT", "500.01").refused(400, "invalid_discount");
        discount(draft, "AMOUNT", "-0.01").refused(400, "invalid_discount");
    }

    @Test
    void theDiscountIsComparedWithTheNewPrices() {
        Answer draft = draft(sara, finished(omar, mona, filling)).ok();
        edit(sara, draft, request(lines(draft, 300), "AMOUNT", 400, 0)).refused(400, "invalid_discount");
        assertMoney(edit(sara, draft, request(lines(draft, 700), "AMOUNT", 600, 0)).ok(), "$.total", "100");
    }

    @Test
    void aRefusedChangeChangesNothing() {
        Answer draft = draft(sara, finished(omar, mona, filling)).ok();
        edit(sara, draft, request(lines(draft, 300), "PERCENT", 101, 14)).refused(400, "invalid_discount");
        assertThat(open(sara, draft).body()).isEqualTo(draft.body());
    }

    @Test
    void takingTheDiscountAwayClearsItsValue() {
        Answer draft = draft(sara, finished(omar, mona, filling)).ok();
        discount(draft, "PERCENT", 10).ok();
        Answer without = discount(draft, "NONE", 10).ok();
        assertMoney(without, "$.discountValue", "0");
        assertMoney(without, "$.total", "500");
    }

    @Test
    void pricesAreRoundedHalfUp() {
        Answer draft = draft(sara, finished(omar, mona, rootCanal, filling)).ok();
        Answer saved = changePrices(sara, draft, "1.005", "2.004").ok();
        assertPrices(saved, "1.01", "2.00");
        assertMoney(saved, "$.total", "3.01");
    }

    @Test
    void valuesThatMakeNoSenseAreRefused() {
        Answer draft = draft(sara, finished(omar, mona, filling)).ok();
        var line = lines(draft, 500);
        changePrices(sara, draft, -1).refused(400, "validation_failed");
        edit(sara, draft, request(line, "NONE", 0, -1)).refused(400, "validation_failed");
        edit(sara, draft, request(line, "NONE", 0, "100.01")).refused(400, "validation_failed");
        edit(sara, draft, request(line, "HALF", 0, 0)).refused(400, "validation_failed");
        edit(sara, draft, Map.of("lines", line)).refused(400, "validation_failed");
        put(sara, "/api/receipts/999", request(line, "NONE", 0, 0)).refused(404, "not_found");
        assertMoney(edit(sara, draft, request(line, "NONE", 0, 100)).ok(), "$.total", "1000");
    }

    /** A colleague opened the visit again while this receipt was on the screen, so its lines are not the same any more. */
    @Test
    void aChangeToOldLinesIsRefused() {
        long visit = finished(omar, mona, filling);
        Answer old = draft(sara, visit).ok();
        treat(visit, rootCanal, null);
        Answer fresh = draft(heba, visit).ok();

        changePrices(sara, old, 1).refused(409, "receipt_changed");

        assertPrices(open(sara, fresh), "500", "1500");
    }

    @Test
    void aChangedPriceRemembersWhoChangedItUntilItIsTheUsualPriceAgain() {
        Answer draft = draft(sara, finished(omar, mona, filling)).ok();
        changePrices(sara, draft, 450).ok();
        changePrices(heba, draft, 450).ok(); // saved without changing the price
        assertThat(open(ahmed, draft).<String>at("$.lines[0].priceChangedByName")).isEqualTo("Sara");

        changePrices(heba, draft, 400).ok();
        assertThat(open(ahmed, draft).<String>at("$.lines[0].priceChangedByName")).isEqualTo("Heba");

        changePrices(heba, draft, 500).ok();
        assertThat(open(ahmed, draft).has("$.lines[0].priceChangedByName")).isFalse();
    }

    @Test
    void theHistoryKeepsWhoChangedAPriceFromWhatToWhat() {
        Answer draft = draft(sara, finished(omar, mona, filling)).ok();
        changePrices(sara, draft, 450).ok();
        changePrices(sara, draft, 450).ok();

        Answer changes = get(ahmed, "/api/audit?type=RECEIPT&recordId=" + draft.id()).ok();
        assertThat(changes.<List<?>>at("$")).as("saving the same again is no change").hasSize(1);
        assertThat(changes.<String>at("$[0].changedByName")).isEqualTo("Sara");
        assertMoney(changes, "$[0].before.total", "500");
        assertMoney(changes, "$[0].after.total", "450");
        assertMoney(changes, "$[0].after.lines[0].defaultPrice", "500");
        assertThat(changes.<Map<String, Object>>at("$[0].after")).doesNotContainKeys("patientName", "taxRatePercent");
    }

    @Test
    void aChangedReceiptWithManyLinesStaysInOrder() {
        long visit = inTreatment(omar, mona);
        for (String tooth : List.of("11", "12", "13", "14")) treat(visit, filling, tooth);
        Answer draft = draft(sara, visit).ok();
        var lines = lines(draft, 1, 2, 3, 4);
        Collections.reverse(lines);

        edit(sara, draft, request(lines, "NONE", 0, 0)).ok();

        assertPrices(open(sara, draft), "1", "2", "3", "4");
    }
}
