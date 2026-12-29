package com.dentistry.payroll.internal;

import static java.util.Collections.nCopies;
import static org.assertj.core.api.Assertions.assertThat;

import com.dentistry.Answer;
import com.dentistry.ApiTest;
import com.dentistry.AtTheSameTime;
import com.dentistry.identity.Permission;
import com.dentistry.identity.Role;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/** The salaries of a month. Today is 4 January 2027. */
class PayrollIntegrationTest extends ApiTest {

    @Autowired TransactionTemplate transaction;
    Person manager;
    Person sara;
    Person karim;

    @BeforeEach
    void setUp() {
        manager = person("youssef", List.of(Role.DENTIST), Permission.PAYROLL_MANAGE);
        sara = person("sara", Role.RECEPTIONIST);
        karim = person("karim", Role.ASSISTANT);
        setTerms(sara, 10_000, "2026-01-01");
    }

    @Test
    void theExampleOfTheSpec() {
        setTerms(karim, 6000, "2026-01-01");
        var row = enterHours("2027-01", sara, 6, 3).ok();
        assertThat(row.<Integer>at("$.userId")).isEqualTo((int) sara.id());
        assertThat(row.<String>at("$.fullName")).isEqualTo("Sara");
        assertThat(row.number("$.monthlySalary")).isEqualByComparingTo("10000");
        assertThat(row.number("$.hourPrice")).isEqualByComparingTo("115.38");
        assertThat(row.number("$.extraHours")).isEqualByComparingTo("6");
        assertThat(row.number("$.missingHours")).isEqualByComparingTo("3");
        assertThat(row.number("$.finalSalary")).isEqualByComparingTo("10346.15");

        var month = month("2027-01");
        assertThat(month.<String>at("$.month")).isEqualTo("2027-01");
        assertThat(month.number("$.overtimeMultiplier")).isEqualByComparingTo("1");
        assertThat(month.<List<String>>at("$.rows[*].fullName")).containsExactly("Karim", "Sara");
        assertThat(month.number("$.total")).isEqualByComparingTo("16346.15");
    }

    @Test
    void aMonthWithoutHoursIsTheFixedSalary() {
        var month = month("2027-01");
        assertThat(month.<List<?>>at("$.rows")).as("Karim has no salary yet").hasSize(1);
        assertThat(month.number("$.rows[0].extraHours")).isEqualByComparingTo("0");
        assertThat(month.number("$.rows[0].finalSalary")).isEqualByComparingTo("10000");
        assertThat(jdbc.queryForObject("select count(*) from monthly_payroll", Integer.class))
                .as("looking saves nothing").isZero();
    }

    @Test
    void hoursCanBeCorrected() {
        enterHours("2026-12", sara, 6, 3).ok();
        assertThat(enterHours("2026-12", sara, 0, 0).ok().number("$.finalSalary")).isEqualByComparingTo("10000");
        assertThat(month("2026-12").<List<?>>at("$.rows")).hasSize(1);
        assertThat(month("2027-01").number("$.total")).isEqualByComparingTo("10000");
    }

    @Test
    void aSavedMonthKeepsItsOwnMultiplier() {
        enterHours("2027-01", sara, 6, 3).ok();
        multiplier("1.5");

        assertThat(month("2027-01").number("$.overtimeMultiplier")).isEqualByComparingTo("1");
        assertThat(month("2027-01").number("$.total")).isEqualByComparingTo("10346.15");
        assertThat(enterHours("2027-01", sara, 6, 0).ok().number("$.finalSalary")).isEqualByComparingTo("10692.31");

        assertThat(month("2027-02").number("$.overtimeMultiplier")).isEqualByComparingTo("1.5");
        assertThat(enterHours("2027-02", sara, 6, 3).ok().number("$.finalSalary")).isEqualByComparingTo("10692.31");
    }

    /** Karim was first, although Sara's account is older. */
    @Test
    void theMonthShowsTheMultiplierOfWhoeverWasEnteredFirst() {
        setTerms(karim, 6000, "2026-01-01");
        enterHours("2027-01", karim, 1, 0).ok();
        multiplier("1.5");
        enterHours("2027-01", sara, 1, 0).ok();
        assertThat(month("2027-01").number("$.overtimeMultiplier")).isEqualByComparingTo("1");
    }

    @Test
    void whoLeftStaysInTheMonthsTheyWerePaid() {
        enterHours("2026-12", sara, 1, 0).ok();
        jdbc.update("update app_user set active = false where id = ?", sara.id());

        assertThat(month("2026-12").<List<String>>at("$.rows[*].fullName")).containsExactly("Sara");
        assertThat(month("2027-01").<List<?>>at("$.rows")).isEmpty();
        enterHours("2026-12", sara, 2, 0).ok();
    }

    @Test
    void whoBecameADentistStaysInTheMonthsTheyWerePaid() {
        enterHours("2026-12", sara, 1, 0).ok();
        jdbc.update("insert into user_role values (?, 'DENTIST')", sara.id());

        assertThat(month("2026-12").<List<?>>at("$.rows")).hasSize(1);
        assertThat(month("2027-01").<List<?>>at("$.rows")).isEmpty();
    }

    @Test
    void hoursNeedASalaryFirst() {
        enterHours("2027-01", karim, 1, 0).refused(409, "no_salary_terms");
        enterHours("2027-01", manager, 1, 0).refused(409, "no_salary_terms");
        enterHours("2025-12", sara, 1, 0).refused(409, "no_salary_terms");
        put(manager, "/api/payroll/months/2027-01/99", hours(1, 0)).refused(404, "not_found");
        assertThat(month("2025-12").number("$.total")).isEqualByComparingTo("0");
    }

    @Test
    void hoursAreRoundedToTwoDecimals() {
        var row = enterHours("2027-01", sara, 1.255, 0.504).ok();
        assertThat(row.number("$.extraHours")).isEqualByComparingTo("1.26");
        assertThat(row.number("$.missingHours")).isEqualByComparingTo("0.5");
        assertThat(row.number("$.finalSalary")).isEqualByComparingTo("10087.69");
    }

    @Test
    void impossibleHoursAreRefused() {
        for (Object wrong : List.of(-0.01, 744.01, "many")) {
            enterHours("2027-01", sara, wrong, 0).refused(400, "validation_failed");
            enterHours("2027-01", sara, 0, wrong).refused(400, "validation_failed");
        }
        String january = "/api/payroll/months/2027-01/" + sara.id();
        put(manager, january, Map.of("extraHours", 1)).refused(400, "validation_failed");
        put(manager, january, Map.of("missingHours", 1)).refused(400, "validation_failed");
        get(manager, "/api/payroll/months/2027-13").refused(400, "validation_failed");
        get(manager, "/api/payroll/months/january").refused(400, "validation_failed");
        enterHours("2027-01", sara, 744, 0).ok();
    }

    @Test
    void fourPeopleEnteringTheFirstHoursTogetherMakeOneRow() {
        month("2027-01");
        AtTheSameTime.send(nCopies(4, () -> enterHours("2027-01", sara, 6, 3))).forEach(Answer::ok);

        assertThat(month("2027-01").number("$.total")).isEqualByComparingTo("10346.15");
        assertThat(jdbc.queryForObject("select count(*) from monthly_payroll", Integer.class)).isEqualTo(1);
    }

    @Test
    void aRaiseAndTheHoursSavedAtTheSameMomentBothCount() {
        enterHours("2027-01", sara, 1, 0).ok();
        AtTheSameTime.sendWhileHeld("select 1 from monthly_payroll for update", jdbc, transaction, List.of(
                () -> put(manager, "/api/payroll/terms/" + sara.id(), terms(20_000, "2027-01-01")),
                () -> enterHours("2027-01", sara, 6, 3))).forEach(Answer::ok);

        var january = month("2027-01");
        assertThat(january.number("$.rows[0].monthlySalary")).isEqualByComparingTo("20000");
        assertThat(january.number("$.rows[0].extraHours")).isEqualByComparingTo("6");
        assertThat(january.number("$.total")).isEqualByComparingTo("20692.31");
    }

    // ----- helpers -----

    private static Map<String, Object> terms(Object salary, String from) {
        return Map.of("monthlySalary", salary, "daysPerWeek", 4, "hoursPerDay", 5, "effectiveFrom", from);
    }

    private void setTerms(Person who, Object salary, String from) {
        put(manager, "/api/payroll/terms/" + who.id(), terms(salary, from)).ok();
    }

    private static Map<String, Object> hours(Object extra, Object missing) {
        return Map.of("extraHours", extra, "missingHours", missing);
    }

    private Answer enterHours(String month, Person who, Object extra, Object missing) {
        return put(manager, "/api/payroll/months/" + month + "/" + who.id(), hours(extra, missing));
    }

    private Answer month(String month) {
        return get(manager, "/api/payroll/months/" + month).ok();
    }

    private void multiplier(String value) {
        jdbc.update("update clinic_settings set overtime_multiplier = ?::numeric", value);
    }
}
