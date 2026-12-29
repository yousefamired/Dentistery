package com.dentistry.billing.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.dentistry.Answer;
import com.dentistry.VisitApiTest;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;

/** Taking the money: from then on the receipt has a number and nothing on it changes any more. */
class ReceiptPaymentIntegrationTest extends VisitApiTest {

    private long count(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Long.class);
    }

    private List<String> numbers() {
        return jdbc.queryForList("select number from receipt where number is not null order by id", String.class);
    }

    private Answer add(long visit, long service) {
        return post(karim, "/api/visits/" + visit + "/treatments", treatment(service, null, ""));
    }

    @Test
    void payingGivesTheReceiptANumberAndSaysWhoTookTheMoney() {
        long visit = finished(omar, mona, filling);
        clock.set(MONDAY + "T10:30");

        Answer paid = pay(sara, draft(sara, visit).ok(), "CARD").ok();

        assertThat(paid.<String>at("$.status")).isEqualTo("PAID");
        assertThat(paid.<String>at("$.number")).isEqualTo("00001");
        assertThat(paid.<String>at("$.method")).isEqualTo("CARD");
        assertThat(paid.number("$.issuedById")).isEqualByComparingTo("" + sara.id());
        assertThat(paid.<String>at("$.issuedByName")).isEqualTo("Sara");
        assertThat(paid.<String>at("$.issuedAt")).isEqualTo("2027-01-04T08:30:00Z");
        assertThat(paid.has("$.lines[0].defaultPrice")).isFalse();
        assertThat(get(sara, "/api/receipts/" + paid.id()).body()).isEqualTo(paid.body());
        assertThat(jdbc.queryForMap("select receipt_id, amount, method, received_by from payment")).isEqualTo(Map.of(
                "receipt_id", paid.id(), "amount", new BigDecimal("500.00"), "method", "CARD",
                "received_by", sara.id()));
    }

    @Test
    void theNextReceiptHasTheNextNumber() {
        paid(sara, finished(omar, mona, filling));
        draft(sara, finished(omar, mona, filling)).ok(); // a draft takes no number
        paid(heba, finished(omar, youssef, filling));
        assertThat(numbers()).containsExactly("00001", "00002");
    }

    /** Java writes numbers with the digits of the computer's language, and the clinic's computer may be Arabic. */
    @Test
    void theNumberLooksTheSameOnAnArabicComputer() {
        Answer draft = draft(sara, finished(omar, mona, filling)).ok();
        Locale usual = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"));
            assertThat(pay(sara, draft, "CASH").ok().<String>at("$.number")).isEqualTo("00001");
        } finally {
            Locale.setDefault(usual);
        }
    }

    @Test
    void theAmountMustBeWhatTheServerSays() {
        Answer draft = draft(sara, finished(omar, mona, filling)).ok();
        for (Object wrong : List.of(499.99, 500.01, 0, -500)) {
            pay(sara, draft.id(), "CASH", wrong).refused(409, "receipt_changed");
        }
        pay(sara, draft.id(), "CASH", "500.0").ok();
        assertThat(numbers()).as("the refused ones took no number").containsExactly("00001");
    }

    @Test
    void aPaymentIsCashOrCardAndHasAnAmount() {
        long receipt = draft(sara, finished(omar, mona, filling)).ok().id();
        pay(sara, receipt, "CHEQUE", 500).refused(400, "validation_failed");
        String url = "/api/receipts/" + receipt + "/issue";
        post(sara, url, Map.of("total", 500)).refused(400, "validation_failed");
        post(sara, url, Map.of("method", "CASH")).refused(400, "validation_failed");
        pay(sara, 999, "CASH", 500).refused(404, "not_found");
    }

    @Test
    void aFreeVisitGetsAReceiptToo() {
        Answer draft = draft(sara, finished(omar, mona, filling)).ok();
        Answer free = put(sara, "/api/receipts/" + draft.id(), Map.of(
                "lines", List.of(Map.of("id", draft.at("$.lines[0].id"), "price", 500)),
                "discountType", "PERCENT", "discountValue", 100, "taxRatePercent", 14)).ok();

        assertThat(pay(sara, free, "CASH").ok().<String>at("$.number")).isEqualTo("00001");
    }

    @Test
    void aPaidReceiptIsLocked() {
        long visit = finished(omar, mona, filling);
        Answer paid = paid(sara, visit);
        var sameAgain = Map.of("lines", List.of(Map.of("id", paid.at("$.lines[0].id"), "price", 1)),
                "discountType", "NONE", "discountValue", 0, "taxRatePercent", 0);

        put(sara, "/api/receipts/" + paid.id(), sameAgain).refused(409, "receipt_locked");
        pay(sara, paid, "CASH").refused(409, "receipt_locked");
        draft(sara, visit).refused(409, "receipt_exists");

        cancel(sara, paid.id()).ok();
        put(sara, "/api/receipts/" + paid.id(), sameAgain).refused(409, "receipt_locked");
        pay(sara, paid, "CASH").refused(409, "receipt_locked");
        assertThat(count("payment")).isEqualTo(1);
    }

    @Test
    void aNewPriceListDoesNotChangeAPaidReceipt() {
        Answer paid = paid(sara, finished(omar, mona, filling));
        changePrice(filling, "Filling", "999");

        Answer later = get(ahmed, "/api/receipts/" + paid.id()).ok();
        assertThat(later.number("$.total")).isEqualByComparingTo("500");
        assertThat(later.number("$.lines[0].defaultPrice")).isEqualByComparingTo("500");
    }

    // ----- the visit changed while the receipt was on the screen -----

    @Test
    void whatWasAddedMeanwhileCannotSlipThroughUnpaid() {
        long visit = finished(omar, mona, filling);
        Answer old = draft(sara, visit).ok();
        long added = treat(visit, rootCanal, null);

        pay(sara, old, "CASH").refused(409, "receipt_changed");
        pay(sara, old.id(), "CASH", 2000).refused(409, "receipt_changed");

        pay(sara, draft(sara, visit).ok(), "CASH").ok();
        delete(karim, "/api/treatments/" + added).refused(409, "visit_paid");
    }

    @Test
    void anotherToothOrServiceHasToBeSeenBeforePaying() {
        long visit = inTreatment(omar, mona);
        long treatment = treat(visit, filling, "36");
        Answer old = draft(sara, visit).ok();

        put(karim, "/api/treatments/" + treatment, treatment(filling, "37", "")).ok();
        pay(sara, old, "CASH").refused(409, "receipt_changed");

        long samePrice = service("Extraction", "500");
        put(karim, "/api/treatments/" + treatment, treatment(samePrice, "36", "")).ok();
        pay(sara, old, "CASH").refused(409, "receipt_changed");
    }

    @Test
    void newNotesDoNotStopThePayment() {
        long visit = inTreatment(omar, mona);
        long treatment = treat(visit, filling, "36");
        Answer draft = draft(sara, visit).ok();
        put(karim, "/api/treatments/" + treatment, treatment(filling, "36", "deep")).ok();
        pay(sara, draft, "CASH").ok();
    }

    // ----- several people at once -----

    @Test
    void manyPaymentsAtOnceGiveNumbersWithoutGapsOrDoubles() {
        List<Answer> drafts = new ArrayList<>();
        for (int i = 0; i < 8; i++) drafts.add(draft(sara, finished(omar, mona, filling)).ok());
        tokenOf(sara);
        tokenOf(heba);

        List<Callable<Answer>> payments = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            Person who = i % 2 == 0 ? sara : heba;
            Answer draft = drafts.get(i);
            Object total = i == 3 ? 1 : 500; // one of them is refused in between
            payments.add(() -> pay(who, draft.id(), "CASH", total));
        }
        List<Answer> answers = together(payments);

        answers.remove(3).refused(409, "receipt_changed");
        assertThat(answers.stream().map(a -> a.ok().<String>at("$.number"))).containsExactlyInAnyOrder(
                "00001", "00002", "00003", "00004", "00005", "00006", "00007");
        assertThat(pay(sara, drafts.get(3), "CASH").ok().<String>at("$.number")).isEqualTo("00008");
    }

    @Test
    void twoPeopleWhoTakeTheSameMoneyTogetherTakeItOnce() {
        Answer draft = draft(sara, finished(omar, mona, filling)).ok();
        tokenOf(sara);
        tokenOf(heba);

        List<Answer> answers = together(List.of(() -> pay(sara, draft, "CASH"), () -> pay(heba, draft, "CARD"),
                () -> pay(sara, draft, "CASH")));

        assertThat(answers).filteredOn(a -> a.status() == 200).hasSize(1);
        assertThat(answers).filteredOn(a -> a.status() != 200).hasSize(2)
                .allSatisfy(a -> a.refused(409, "receipt_locked"));
        assertThat(count("payment")).isEqualTo(1);
        assertThat(numbers()).containsExactly("00001");
    }

    /** Whoever comes first wins, and the other one hears about it. A treatment is never lost between the two. */
    @Test
    void aTreatmentIsNeverAddedWhileSomebodyPays() {
        tokenOf(sara);
        tokenOf(karim);
        for (int round = 0; round < 6; round++) {
            long visit = finished(omar, mona, filling);
            Answer draft = draft(sara, visit).ok();

            List<Answer> both = together(List.of(() -> pay(sara, draft, "CASH"), () -> add(visit, rootCanal)));

            Answer payment = both.get(0);
            Answer treatment = both.get(1);
            if (payment.status() == 200) {
                treatment.refused(409, "visit_paid");
            } else {
                payment.refused(409, "receipt_changed");
                treatment.ok();
            }
        }
    }

    /** One changes the price while the other takes the old amount: the patient never pays another total than the receipt has. */
    @Test
    void aPriceIsNeverChangedWhileSomebodyPays() {
        tokenOf(sara);
        tokenOf(heba);
        for (int round = 0; round < 6; round++) {
            Answer draft = draft(sara, finished(omar, mona, filling)).ok();
            var cheaper = Map.of("lines", List.of(Map.of("id", draft.at("$.lines[0].id"), "price", 400)),
                    "discountType", "NONE", "discountValue", 0, "taxRatePercent", 0);

            List<Answer> both = together(List.of(() -> pay(sara, draft, "CASH"),
                    () -> put(heba, "/api/receipts/" + draft.id(), cheaper)));

            if (both.get(0).status() == 200) {
                both.get(1).refused(409, "receipt_locked");
            } else {
                both.get(0).refused(409, "receipt_changed");
                both.get(1).ok();
            }
        }
        assertThat(jdbc.queryForList("select r.id from receipt r join payment p on p.receipt_id = r.id where p.amount <> r.total"))
                .isEmpty();
    }
}
