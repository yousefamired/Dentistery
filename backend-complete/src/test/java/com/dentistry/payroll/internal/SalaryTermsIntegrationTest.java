package com.dentistry.payroll.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.dentistry.Answer;
import com.dentistry.ApiTest;
import com.dentistry.identity.Permission;
import com.dentistry.identity.Role;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** What people earn, and from when. Today is 4 January 2027. */
class SalaryTermsIntegrationTest extends ApiTest {

    Person manager;
    Person sara;

    @BeforeEach
    void setUp() {
        manager = person("youssef", List.of(Role.DENTIST), Permission.PAYROLL_MANAGE);
        sara = person("sara", Role.RECEPTIONIST);
    }

    @Test
    void onlyPeopleWithTheSalaryPermissionSeeOrChangeSalaries() {
        Person admin = person("boss", Role.ADMIN);
        for (Person who : List.of(manager, admin)) {
            everyRequest(who).forEach(Answer::ok);
        }
        Person finance = person("mona", List.of(Role.DENTIST), Permission.FINANCE_VIEW, Permission.STAFF_SCHEDULE_MANAGE);
        for (Person who : List.of(finance, sara, person("karim", Role.ASSISTANT))) {
            everyRequest(who).forEach(answer -> answer.refused(403, "forbidden"));
        }
        everyRequest(null).forEach(answer -> answer.refused(401, "not_authenticated"));
    }

    @Test
    void receptionistsAndAssistantsAreEmployees() {
        person("karim", Role.ASSISTANT);
        person("heba", List.of(Role.ADMIN, Role.RECEPTIONIST));
        person("boss", Role.ADMIN);
        person("omar", List.of(Role.DENTIST, Role.ASSISTANT));
        leaves(person("nada", Role.ASSISTANT));

        var list = get(manager, "/api/payroll/terms").ok();
        assertThat(list.<List<String>>at("$[*].fullName")).containsExactly("Heba", "Karim", "Sara");
        assertThat(list.<Object>at("$[0].terms")).isNull();
    }

    @Test
    void nobodyElseGetsASalary() {
        Person nada = person("nada", Role.ASSISTANT);
        leaves(nada);
        for (long id : List.of(manager.id(), person("boss", Role.ADMIN).id(), nada.id(), 99L)) {
            setTerms(id, 5000, "2027-01-01").refused(404, "not_found");
        }
    }

    @Test
    void theListShowsTheNewestTerms() {
        setTerms(sara.id(), 6000, "2026-01-01").ok();
        var raised = setTerms(sara.id(), 7000, "2027-02-01").ok();
        assertThat(raised.<String>at("$.fullName")).isEqualTo("Sara");

        var terms = get(manager, "/api/payroll/terms").ok();
        assertThat(terms.<Integer>at("$[0].userId")).isEqualTo((int) sara.id());
        assertThat(terms.number("$[0].terms.monthlySalary")).isEqualByComparingTo("7000");
        assertThat(terms.<Integer>at("$[0].terms.daysPerWeek")).isEqualTo(4);
        assertThat(terms.number("$[0].terms.hoursPerDay")).isEqualByComparingTo("5");
        assertThat(terms.<String>at("$[0].terms.effectiveFrom")).isEqualTo("2027-02-01");
    }

    @Test
    void aMonthIsPaidWithTheTermsOfItsLastDay() {
        setTerms(sara.id(), 6000, "2026-11-01").ok();
        setTerms(sara.id(), 7000, "2027-01-31").ok();
        setTerms(sara.id(), 8000, "2027-03-01").ok();

        assertThat(get(manager, "/api/payroll/months/2026-10").ok().<List<?>>at("$.rows")).isEmpty();
        assertThat(salaryIn("2026-11")).isEqualTo("6000");
        assertThat(salaryIn("2026-12")).isEqualTo("6000");
        assertThat(salaryIn("2027-01")).isEqualTo("7000");
        assertThat(salaryIn("2027-02")).isEqualTo("7000");
        assertThat(salaryIn("2027-03")).isEqualTo("8000");
    }

    @Test
    void aSecondChangeForTheSameDayReplacesTheFirst() {
        setTerms(sara.id(), 6000, "2027-01-01").ok();
        setTerms(sara.id(), 6500, "2027-01-01").ok();
        assertThat(salaryIn("2027-01")).isEqualTo("6500");
        assertThat(jdbc.queryForObject("select count(*) from salary_terms", Integer.class)).isEqualTo(1);
    }

    @Test
    void aRaiseNeverChangesASavedPastMonth() {
        setTerms(sara.id(), 6000, "2026-01-01").ok();
        enterHours("2026-12", 2);
        enterHours("2027-01", 3);

        setTerms(sara.id(), 7000, "2026-12-01").ok();

        assertThat(salaryIn("2026-12")).isEqualTo("6000");
        assertThat(salaryIn("2027-01")).isEqualTo("7000");
        var january = get(manager, "/api/payroll/months/2027-01");
        assertThat(january.number("$.rows[0].extraHours")).as("the hours stay").isEqualByComparingTo("3");
    }

    @Test
    void aRaiseOfNextMonthLeavesThisMonthAlone() {
        setTerms(sara.id(), 6000, "2026-01-01").ok();
        enterHours("2027-01", 3);
        enterHours("2027-02", 1);
        setTerms(sara.id(), 7000, "2027-02-01").ok();
        assertThat(salaryIn("2027-01")).isEqualTo("6000");
        assertThat(salaryIn("2027-02")).isEqualTo("7000");
    }

    /** At half past midnight in Cairo it is still yesterday in UTC. */
    @Test
    void aMonthIsPastWhenItIsOverInTheClinic() {
        setTerms(sara.id(), 6000, "2026-01-01").ok();
        enterHours("2027-01", 3);

        clock.set("2027-01-31T23:30");
        setTerms(sara.id(), 6500, "2027-01-01").ok();
        assertThat(salaryIn("2027-01")).isEqualTo("6500");

        clock.set("2027-02-01T00:30");
        setTerms(sara.id(), 7000, "2027-01-01").ok();
        assertThat(salaryIn("2027-01")).isEqualTo("6500");
        assertThat(salaryIn("2027-02")).isEqualTo("7000");
    }

    @Test
    void salaryAndHoursAreRoundedToTwoDecimals() {
        var body = new HashMap<>(terms(6000.005, "2027-01-01"));
        body.put("hoursPerDay", 7.254);
        var saved = put(manager, "/api/payroll/terms/" + sara.id(), body).ok();
        assertThat(saved.number("$.terms.monthlySalary")).isEqualByComparingTo("6000.01");
        assertThat(saved.number("$.terms.hoursPerDay")).isEqualByComparingTo("7.25");
    }

    @Test
    void impossibleTermsAreRefused() {
        Map<String, List<?>> wrong = Map.of("monthlySalary", List.of(-1, 10_000_001, "much"),
                "daysPerWeek", List.of(0, 8), "hoursPerDay", List.of(0, -1, 24.5),
                "effectiveFrom", List.of("2027-02-30", "soon"));
        wrong.forEach((field, values) -> values.forEach(value -> refusedTerms(field, value)));
        wrong.keySet().forEach(field -> refusedTerms(field, null));
        assertThat(jdbc.queryForObject("select count(*) from salary_terms", Integer.class)).isZero();
    }

    // ----- helpers -----

    private static Map<String, Object> terms(Object salary, String from) {
        return Map.of("monthlySalary", salary, "daysPerWeek", 4, "hoursPerDay", 5, "effectiveFrom", from);
    }

    private Answer setTerms(long userId, Object salary, String from) {
        return put(manager, "/api/payroll/terms/" + userId, terms(salary, from));
    }

    private void refusedTerms(String field, Object value) {
        var body = new HashMap<>(terms(6000, "2027-01-01"));
        body.put(field, value);
        put(manager, "/api/payroll/terms/" + sara.id(), body).refused(400, "validation_failed");
    }

    private void enterHours(String month, double extra) {
        put(manager, "/api/payroll/months/" + month + "/" + sara.id(),
                Map.of("extraHours", extra, "missingHours", 0)).ok();
    }

    /** Sara's fixed salary in that month. */
    private String salaryIn(String month) {
        return get(manager, "/api/payroll/months/" + month).ok().number("$.rows[0].monthlySalary")
                .stripTrailingZeros().toPlainString();
    }

    private void leaves(Person who) {
        jdbc.update("update app_user set active = false where id = ?", who.id());
    }

    private List<Answer> everyRequest(Person who) {
        return List.of(get(who, "/api/payroll/terms"),
                put(who, "/api/payroll/terms/" + sara.id(), terms(6000, "2027-01-01")),
                get(who, "/api/payroll/months/2027-01"),
                put(who, "/api/payroll/months/2027-01/" + sara.id(), Map.of("extraHours", 1, "missingHours", 0)));
    }
}
