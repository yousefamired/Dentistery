package com.dentistry.reporting.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.dentistry.Answer;
import com.dentistry.VisitApiTest;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The clinic's income: what was paid, on the day it was paid, without cancelled receipts. */
class RevenueIntegrationTest extends VisitApiTest {

    private Answer revenue(Person who, String from, String to) {
        return get(who, "/api/reports/revenue?from=" + from + "&to=" + to);
    }

    private void assertIncome(String from, String to, String total, int receipts) {
        Answer income = revenue(youssef, from, to).ok();
        assertThat(income.number("$.total")).as(from + " to " + to).isEqualByComparingTo(total);
        assertThat(income.<Integer>at("$.receipts")).isEqualTo(receipts);
    }

    private static BigDecimal sum(Answer answer, String path) {
        return answer.<List<Object>>at(path).stream().map(n -> new BigDecimal(n.toString())).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Test
    void theIncomeOfAPeriodIsTheSumOfItsMonthsAndOfItsDentists() {
        paid(sara, finished(omar, mona, filling));
        paid(heba, finished(omar, youssef, rootCanal));
        clock.set("2027-03-10T09:00");
        paid(sara, finished(omar, mona, filling, filling, filling));

        Answer income = revenue(youssef, "2027-01-01", "2027-03-31").ok();

        assertThat(income.<Map<String, Object>>at("$")).containsOnlyKeys("total", "receipts", "byMonth", "byDentist");
        assertThat(income.number("$.total")).isEqualByComparingTo("3500");
        assertThat(income.<Integer>at("$.receipts")).isEqualTo(3);
        assertThat(income.<List<String>>at("$.byMonth[*].month")).containsExactly("2027-01", "2027-02", "2027-03");
        assertThat(income.number("$.byMonth[0].total")).isEqualByComparingTo("2000");
        assertThat(income.number("$.byMonth[1].total")).as("a month without income").isEqualByComparingTo("0");
        assertThat(income.number("$.byMonth[2].total")).isEqualByComparingTo("1500");
        assertThat(sum(income, "$.byDentist[*].total")).isEqualByComparingTo("3500");
    }

    @Test
    void theDentistWhoBroughtMostComesFirst() {
        paid(sara, finished(omar, mona, filling));
        paid(sara, finished(omar, youssef, rootCanal));

        Answer income = revenue(ahmed, MONDAY, MONDAY).ok();
        assertThat(income.<List<String>>at("$.byDentist[*].dentistName")).containsExactly("Youssef", "Mona");
        assertThat(income.<List<Integer>>at("$.byDentist[*].dentistId")).containsExactly((int) youssef.id(), (int) mona.id());
        assertThat(income.number("$.byDentist[0].total")).isEqualByComparingTo("1500");
    }

    @Test
    void cancelledReceiptsAndDraftsAreNoIncome() {
        paid(sara, finished(omar, mona, filling));
        long wrong = paid(sara, finished(omar, mona, rootCanal)).id();
        draft(sara, finished(omar, mona, rootCanal)).ok();
        assertIncome(MONDAY, MONDAY, "2000", 2);

        cancel(sara, wrong).ok();

        assertIncome(MONDAY, MONDAY, "500", 1);
        assertThat(sum(revenue(youssef, MONDAY, MONDAY), "$.byDentist[*].total")).isEqualByComparingTo("500");
    }

    @Test
    void moneyCountsInTheClinicsMonthInWhichItWasPaid() {
        clock.set("2027-01-31T20:00");
        long visit = finished(omar, mona, filling);
        clock.set("2027-01-31T23:59");
        paid(sara, finished(omar, youssef, rootCanal));
        clock.set("2027-02-01T00:00"); // in UTC this is still January
        paid(sara, visit);

        assertIncome("2027-01-01", "2027-01-31", "1500", 1);
        assertIncome("2027-02-01", "2027-02-28", "500", 1);
        Answer both = revenue(youssef, "2027-01-31", "2027-02-01").ok();
        assertThat(both.number("$.byMonth[0].total")).isEqualByComparingTo("1500");
        assertThat(both.number("$.byMonth[1].total")).isEqualByComparingTo("500");
    }

    @Test
    void aPeriodWithoutIncomeIsZero() {
        assertIncome("2026-02-01", "2027-01-31", "0", 0);
        assertThat(revenue(youssef, "2026-02-01", "2027-01-31").<List<?>>at("$.byMonth")).hasSize(12);
    }

    @Test
    void onlyPeopleWithFinanceViewSeeTheIncome() {
        for (Person who : List.of(mona, sara, karim)) revenue(who, MONDAY, MONDAY).refused(403, "forbidden");
        revenue(null, MONDAY, MONDAY).refused(401, "not_authenticated");
        revenue(ahmed, MONDAY, MONDAY).ok();
    }

    @Test
    void aPeriodNeedsTwoDaysInTheRightOrder() {
        revenue(youssef, TUESDAY, MONDAY).refused(400, "validation_failed");
        revenue(youssef, "2027-01", "2027-02").refused(400, "validation_failed");
        get(youssef, "/api/reports/revenue").refused(400, "validation_failed");
    }
}
