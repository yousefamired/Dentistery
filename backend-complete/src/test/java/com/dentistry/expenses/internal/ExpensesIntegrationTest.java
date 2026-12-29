package com.dentistry.expenses.internal;

import static java.util.Collections.nCopies;
import static org.assertj.core.api.Assertions.assertThat;

import com.dentistry.Answer;
import com.dentistry.ApiTest;
import com.dentistry.AtTheSameTime;
import com.dentistry.identity.Permission;
import com.dentistry.identity.Role;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Today is 4 January 2027. */
class ExpensesIntegrationTest extends ApiTest {

    @Autowired MonthOpener monthOpener;
    Person manager;

    @BeforeEach
    void setUp() {
        manager = person("youssef", List.of(Role.DENTIST), Permission.FINANCE_VIEW);
    }

    @Test
    void onlyPeopleWhoSeeTheFinancesSeeOrChangeExpenses() {
        long rent = addMonthly("Rent", 12_000);
        long paint = addOnce("2027-01", "Paint", 300);
        for (Person who : List.of(manager, person("boss", Role.ADMIN))) {
            everyRequest(who, rent, paint).forEach(Answer::ok);
        }
        Person payroll = person("mona", List.of(Role.DENTIST), Permission.PAYROLL_MANAGE, Permission.PRICE_LIST_MANAGE);
        for (Person who : List.of(payroll, person("sara", Role.RECEPTIONIST), person("karim", Role.ASSISTANT))) {
            everyRequest(who, rent, paint).forEach(answer -> answer.refused(403, "forbidden"));
        }
        everyRequest(null, rent, paint).forEach(answer -> answer.refused(401, "not_authenticated"));
    }

    // ----- monthly costs -----

    @Test
    void aMonthlyCostFillsThisMonthAndEveryNextOne() {
        var added = post(manager, "/api/expenses/recurring", monthly(" Rent ", 12_000, true)).ok();
        assertThat(added.status()).isEqualTo(201);
        assertThat(added.<String>at("$.name")).isEqualTo("Rent");
        assertThat(added.number("$.usualAmount")).isEqualByComparingTo("12000");
        assertThat(added.<Boolean>at("$.active")).isTrue();
        addMonthly("Internet", 600);

        var january = month("2027-01");
        assertThat(january.<String>at("$.month")).isEqualTo("2027-01");
        assertThat(january.<List<String>>at("$.items[*].name")).containsExactly("Rent", "Internet");
        assertThat(january.<Boolean>at("$.items[0].recurring")).isTrue();
        assertThat(january.number("$.total")).isEqualByComparingTo("12600");
        assertThat(amounts("2026-12")).isEmpty();
        assertThat(amounts("2027-02")).as("not before it begins").isEmpty();

        clock.set("2027-02-01T09:00");
        assertThat(amounts("2027-02")).containsExactly("Rent 12000", "Internet 600");
    }

    @Test
    void lookingTwiceFillsOnce() {
        addMonthly("Rent", 12_000);
        month("2027-01");
        monthOpener.openMonths();
        assertThat(amounts("2027-01")).containsExactly("Rent 12000");
    }

    @Test
    void sixPeopleOpeningTheMonthTogetherFillItOnce() {
        addMonthly("Rent", 12_000);
        addMonthly("Internet", 600);
        AtTheSameTime.send(nCopies(6, () -> month("2027-01"))).forEach(answer ->
                assertThat(answer.number("$.total")).isEqualByComparingTo("12600"));
        assertThat(rows()).isEqualTo(2);
    }

    @Test
    void theTimerFillsTheMonthsTheComputerWasOff() {
        addMonthly("Rent", 12_000);
        clock.set("2027-04-10T09:00");
        monthOpener.openMonths();
        assertThat(rows()).isEqualTo(4);
        assertThat(List.of(amounts("2027-01"), amounts("2027-02"), amounts("2027-03"), amounts("2027-04")))
                .containsOnly(List.of("Rent 12000"));
        assertThat(amounts("2027-05")).isEmpty();
    }

    /** At midnight in Cairo it is still 22:00 of the day before in UTC. */
    @Test
    void aMonthBeginsAtMidnightInTheClinic() {
        addMonthly("Rent", 12_000);
        clock.set("2027-01-31T23:59");
        assertThat(amounts("2027-02")).isEmpty();
        clock.set("2027-02-01T00:00");
        assertThat(amounts("2027-02")).containsExactly("Rent 12000");
    }

    @Test
    void anotherUsualAmountCountsFromNextMonth() {
        long rent = addMonthly("Rent", 12_000);
        clock.set("2027-03-10T09:00"); // nobody looked since January
        changeMonthly(rent, "Rent and water", 13_000, true).ok();

        assertThat(amounts("2027-01")).containsExactly("Rent 12000");
        assertThat(amounts("2027-02")).containsExactly("Rent 12000");
        assertThat(amounts("2027-03")).containsExactly("Rent 12000");
        clock.set("2027-04-01T09:00");
        assertThat(amounts("2027-04")).containsExactly("Rent and water 13000");
    }

    @Test
    void aStoppedCostIsNotPaidForThatWhile() {
        long rent = addMonthly("Rent", 12_000);
        changeMonthly(rent, "Rent", 12_000, false).ok();
        assertThat(amounts("2027-01")).as("this month was already due").containsExactly("Rent 12000");

        clock.set("2027-04-10T09:00");
        changeMonthly(rent, "Rent", 12_000, true).ok();
        assertThat(amounts("2027-02")).isEmpty();
        assertThat(amounts("2027-03")).isEmpty();
        assertThat(amounts("2027-04")).containsExactly("Rent 12000");
    }

    @Test
    void stoppedAndStartedInOneMonthIsPaidOnce() {
        long rent = addMonthly("Rent", 12_000);
        changeMonthly(rent, "Rent", 12_000, false).ok();
        changeMonthly(rent, "Rent", 12_000, true).ok();
        assertThat(amounts("2027-01")).containsExactly("Rent 12000");
    }

    @Test
    void aCostThatWasNeverStartedCostsNothing() {
        long garden = post(manager, "/api/expenses/recurring", monthly("Garden", 100, false)).ok().id();
        assertThat(amounts("2027-01")).isEmpty();
        clock.set("2027-03-10T09:00");
        changeMonthly(garden, "Garden", 100, true).ok();
        assertThat(amounts("2027-02")).isEmpty();
        assertThat(amounts("2027-03")).containsExactly("Garden 100");
    }

    @Test
    void theListKeepsStoppedCosts() {
        long rent = addMonthly("Rent", 12_000);
        addMonthly("Internet", 600);
        changeMonthly(rent, "Rent", 12_000, false).ok();
        var list = get(manager, "/api/expenses/recurring").ok();
        assertThat(list.<List<String>>at("$[*].name")).containsExactly("Rent", "Internet");
        assertThat(list.<List<Boolean>>at("$[*].active")).containsExactly(false, true);
    }

    // ----- one month -----

    @Test
    void whatWasReallyPaidCanDifferInOneMonth() {
        addMonthly("Electricity", 900);
        int bill = month("2027-01").at("$.items[0].id");
        var changed = put(manager, "/api/expenses/" + bill, cost(" Electricity (AC) ", 1100.5)).ok();
        assertThat(changed.<String>at("$.name")).isEqualTo("Electricity (AC)");
        assertThat(changed.<Boolean>at("$.recurring")).isTrue();

        clock.set("2027-02-01T09:00");
        assertThat(amounts("2027-01")).containsExactly("Electricity (AC) 1100.5");
        assertThat(amounts("2027-02")).containsExactly("Electricity 900");
        assertThat(get(manager, "/api/expenses/recurring").number("$[0].usualAmount")).isEqualByComparingTo("900");
    }

    @Test
    void aOneOffCostBelongsToOneMonth() {
        addMonthly("Rent", 12_000);
        month("2027-01");
        var paint = post(manager, "/api/expenses/months/2027-01", cost(" Paint ", 300)).ok();
        assertThat(paint.status()).isEqualTo(201);
        assertThat(paint.<String>at("$.name")).isEqualTo("Paint");
        assertThat(paint.<Boolean>at("$.recurring")).isFalse();
        addOnce("2027-01", "Paint", 300);
        addOnce("2025-06", "Chair", 5000);
        addOnce("2027-02", "Party", 50);

        assertThat(amounts("2027-01")).containsExactly("Rent 12000", "Paint 300", "Paint 300");
        assertThat(month("2027-01").number("$.total")).isEqualByComparingTo("12600");
        assertThat(amounts("2025-06")).containsExactly("Chair 5000");
        clock.set("2027-02-01T09:00");
        assertThat(amounts("2027-02")).containsExactlyInAnyOrder("Party 50", "Rent 12000");
    }

    @Test
    void amountsAreRoundedToCents() {
        assertThat(post(manager, "/api/expenses/months/2027-01", cost("Paint", "10.005")).ok().number("$.amount"))
                .isEqualByComparingTo("10.01");
        assertThat(post(manager, "/api/expenses/recurring", monthly("Water", "10.0049", true)).ok().number("$.usualAmount"))
                .isEqualByComparingTo("10");
    }

    @Test
    void impossibleValuesAreRefused() {
        long rent = addMonthly("Rent", 12_000);
        long paint = addOnce("2027-01", "Paint", 300);
        for (var wrong : List.of(cost(" ", 1), cost("P".repeat(121), 1), cost("Paint", -0.01), cost("Paint", 100_000_001),
                cost("Paint", "much"), cost("Paint", null), cost(null, 1))) {
            post(manager, "/api/expenses/months/2027-01", wrong).refused(400, "validation_failed");
            put(manager, "/api/expenses/" + paint, wrong).refused(400, "validation_failed");
        }
        for (var wrong : List.of(monthly(" ", 1, true), monthly("Rent", -1, true), monthly("Rent", null, true),
                monthly("Rent", 1, null))) {
            post(manager, "/api/expenses/recurring", wrong).refused(400, "validation_failed");
            put(manager, "/api/expenses/recurring/" + rent, wrong).refused(400, "validation_failed");
        }
        get(manager, "/api/expenses/months/2027-00").refused(400, "validation_failed");
        post(manager, "/api/expenses/months/soon", cost("Paint", 1)).refused(400, "validation_failed");
        put(manager, "/api/expenses/99", cost("Paint", 1)).refused(404, "not_found");
        changeMonthly(99, "Rent", 1, true).refused(404, "not_found");
        assertThat(amounts("2027-01")).containsExactlyInAnyOrder("Rent 12000", "Paint 300");
    }

    // ----- helpers -----

    private static Map<String, Object> cost(String name, Object amount) {
        var body = new HashMap<String, Object>();
        body.put("name", name);
        body.put("amount", amount);
        return body;
    }

    private static Map<String, Object> monthly(String name, Object usualAmount, Boolean active) {
        var body = new HashMap<String, Object>();
        body.put("name", name);
        body.put("usualAmount", usualAmount);
        body.put("active", active);
        return body;
    }

    private long addMonthly(String name, Object usualAmount) {
        return post(manager, "/api/expenses/recurring", monthly(name, usualAmount, true)).ok().id();
    }

    private Answer changeMonthly(long id, String name, Object usualAmount, boolean active) {
        return put(manager, "/api/expenses/recurring/" + id, monthly(name, usualAmount, active));
    }

    private long addOnce(String month, String name, Object amount) {
        return post(manager, "/api/expenses/months/" + month, cost(name, amount)).ok().id();
    }

    private Answer month(String month) {
        return get(manager, "/api/expenses/months/" + month).ok();
    }

    /** Such as "Rent 12000". */
    private List<String> amounts(String month) {
        return month(month).<List<Map<String, Object>>>at("$.items").stream()
                .map(item -> item.get("name") + " " + ((Number) item.get("amount")).doubleValue())
                .map(text -> text.replaceAll("\\.0$", "")).toList();
    }

    private int rows() {
        return jdbc.queryForObject("select count(*) from monthly_expense", Integer.class);
    }

    private List<Answer> everyRequest(Person who, long rent, long paint) {
        return List.of(get(who, "/api/expenses/months/2027-01"),
                post(who, "/api/expenses/months/2027-01", cost("Lamp", 50)),
                put(who, "/api/expenses/" + paint, cost("Paint", 310)),
                get(who, "/api/expenses/recurring"),
                post(who, "/api/expenses/recurring", monthly("Water", 80, true)),
                put(who, "/api/expenses/recurring/" + rent, monthly("Rent", 12_500, true)));
    }
}
