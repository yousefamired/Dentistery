package com.dentistry.audit.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.dentistry.Answer;
import com.dentistry.ApiTest;
import com.dentistry.AtTheSameTime;
import com.dentistry.identity.Permission;
import com.dentistry.identity.Role;
import com.dentistry.shared.RecordChanged;
import com.dentistry.shared.RecordType;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

/** The change history, for every kind of record that has one. */
class AuditIntegrationTest extends ApiTest {

    /** "history.fields" in the texts of the Angular app. A value without a word there would show up as its code name. */
    static final Set<String> WORDS_OF_THE_DIALOG = Set.of("nameAr", "nameEn", "defaultPrice", "defaultMinutes", "active",
            "service", "tooth", "notes", "recordedByName", "description", "status", "lines", "discountType",
            "discountValue", "taxRatePercent", "subtotal", "discountAmount", "taxAmount", "total", "number", "method",
            "issuedByName", "issuedAt", "cancelReason", "name", "unit", "lowStockLimit", "monthlySalary", "daysPerWeek",
            "hoursPerDay", "effectiveFrom", "month", "extraHours", "missingHours", "hourPrice", "finalSalary", "amount",
            "usualAmount", "recurring", "from");

    @Autowired TransactionTemplate transaction;
    @Autowired ApplicationEventPublisher events;
    Person admin;
    Person dentist;
    Person sara;

    @BeforeEach
    void setUp() {
        admin = person("boss", Role.ADMIN);
        dentist = person("mona", List.of(Role.DENTIST), Permission.values());
        sara = person("sara", Role.RECEPTIONIST);
    }

    // ----- how it works -----

    @Test
    void anEntryTellsWhoWhenAndOnlyWhatChanged() {
        long service = post(dentist, "/api/services", service("Check-up", 200)).ok().id();
        clock.forward(Duration.ofHours(1));
        put(admin, "/api/services/" + service, service("Check-up", 250)).ok();

        var history = history(RecordType.SERVICE, service);
        assertThat(entry(history, 0, "before")).isEqualTo("{defaultPrice=200}");
        assertThat(entry(history, 0, "after")).isEqualTo("{defaultPrice=250}");
        assertThat(history.<List<String>>at("$[*].changedByName")).containsExactly("Boss", "Mona");
        assertThat(history.<List<String>>at("$[*].changedAt"))
                .containsExactly("2027-01-04T08:00:00Z", "2027-01-04T07:00:00Z");
        assertThat(entry(history, 1, "before")).isEqualTo("null");
        assertThat(entry(history, 1, "after"))
                .isEqualTo("{active=true, defaultMinutes=30, defaultPrice=200, nameAr=كشف, nameEn=Check-up}");
    }

    @Test
    void savingWithoutAChangeLeavesNoEntry() {
        long service = post(dentist, "/api/services", service("Check-up", 200)).ok().id();
        put(dentist, "/api/services/" + service, service("Check-up", 200)).ok();
        put(dentist, "/api/services/" + service, service("Check-up", new BigDecimal("200.0"))).ok();
        assertThat(entries(RecordType.SERVICE, service)).isEqualTo(1);

        long gloves = addGloves();
        put(dentist, "/api/supplies/" + gloves, supply("Gloves", new BigDecimal("5.0"))).ok();
        assertThat(entries(RecordType.SUPPLY, gloves)).isZero();

        setTerms(6000, "2027-01-01");
        setTerms(new BigDecimal("6000.00"), "2027-01-01");
        assertThat(entries(RecordType.SALARY_TERMS, sara.id())).isEqualTo(1);
        enterHours("2027-01", 0);
        enterHours("2027-01", new BigDecimal("0.00"));
        assertThat(entries(RecordType.PAYROLL, sara.id())).isZero();
    }

    @Test
    void everyRecordHasItsOwnHistory() {
        long gloves = addGloves();
        long needles = addGloves();
        put(dentist, "/api/supplies/" + gloves, supply("Latex gloves", 5)).ok();
        assertThat(entries(RecordType.SUPPLY, gloves)).isEqualTo(1);
        assertThat(entries(RecordType.SUPPLY, needles)).isZero();
        assertThat(entries(RecordType.SERVICE, gloves)).isZero();
        assertThat(entries(RecordType.SUPPLY, 99)).isZero();
    }

    @Test
    void onlyTheAdminReadsTheHistory() {
        String url = "/api/audit?type=SALARY_TERMS&recordId=1";
        for (Person who : List.of(dentist, sara, person("karim", Role.ASSISTANT))) {
            get(who, url).refused(403, "forbidden");
        }
        get(null, url).refused(401, "not_authenticated");
        get(admin, url).ok();
    }

    @Test
    void aQuestionWithoutARecordIsRefused() {
        get(admin, "/api/audit?type=SUPPLY").refused(400, "validation_failed");
        get(admin, "/api/audit?recordId=1").refused(400, "validation_failed");
        get(admin, "/api/audit?type=PATIENT&recordId=1").refused(400, "validation_failed");
        get(admin, "/api/audit?type=SUPPLY&recordId=gloves").refused(400, "validation_failed");
    }

    @Test
    void whoLeftIsStillNamed() {
        long gloves = addGloves();
        put(dentist, "/api/supplies/" + gloves, supply("Gloves", 6)).ok();
        jdbc.update("update app_user set active = false where id = ?", dentist.id());
        assertThat(history(RecordType.SUPPLY, gloves).<String>at("$[0].changedByName")).isEqualTo("Mona");
    }

    // ----- a change and its entry belong together -----

    @Test
    void theDatabaseRefusesToChangeOrDeleteAnEntry() {
        post(dentist, "/api/services", service("Check-up", 200)).ok();
        assertThatThrownBy(() -> jdbc.update("update audit_entry set changed_by = 1")).hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.update("delete from audit_entry")).hasMessageContaining("append-only");
    }

    @Test
    void aChangeThatFailsLeavesNoEntry() {
        long gloves = addGloves();
        withRule("supply", "name <> 'Forbidden'", () ->
                assertThatThrownBy(() -> put(dentist, "/api/supplies/" + gloves, supply("Forbidden", 5)))
                        .isInstanceOf(AssertionError.class));
        assertThat(entries(RecordType.SUPPLY, gloves)).isZero();
    }

    @Test
    void aChangeWithoutItsEntryDoesNotHappen() {
        long gloves = addGloves();
        withRule("audit_entry", "record_type <> 'SUPPLY'", () ->
                assertThatThrownBy(() -> put(dentist, "/api/supplies/" + gloves, supply("Latex gloves", 5)))
                        .isInstanceOf(AssertionError.class));
        assertThat(get(dentist, "/api/supplies").<String>at("$[0].name")).isEqualTo("Gloves");
    }

    @Test
    void historyIsOnlyWrittenInsideATransaction() {
        var change = new RecordChanged(RecordType.SUPPLY, 1, admin.id(), null, Map.of("name", "Gloves"));
        assertThatThrownBy(() -> events.publishEvent(change)).isInstanceOf(IllegalTransactionStateException.class);
    }

    /** Otherwise one of the two values would be gone without a trace. */
    @Test
    void whenTwoPeopleSaveTogetherTheSecondEntryStartsWhereTheFirstEnded() {
        long rent = post(admin, "/api/expenses/recurring", monthlyCost(1000)).ok().id();
        get(admin, "/api/expenses/months/2027-01").ok();
        savedTogether(RecordType.RECURRING_EXPENSE, rent, "recurring_expense", "usualAmount",
                "/api/expenses/recurring/" + rent, monthlyCost(1100), monthlyCost(1200));

        long paint = post(admin, "/api/expenses/months/2027-01", Map.of("name", "Paint", "amount", 1000)).ok().id();
        savedTogether(RecordType.EXPENSE, paint, "monthly_expense", "amount", "/api/expenses/" + paint,
                Map.of("name", "Paint", "amount", 1100), Map.of("name", "Paint", "amount", 1200));

        long gloves = addGloves();
        savedTogether(RecordType.SUPPLY, gloves, "supply", "lowStockLimit", "/api/supplies/" + gloves,
                supply("Gloves", 1100), supply("Gloves", 1200));

        setTerms(1000, "2027-01-01");
        savedTogether(RecordType.SALARY_TERMS, sara.id(), "salary_terms", "monthlySalary",
                "/api/payroll/terms/" + sara.id(), terms(1100, "2027-01-01"), terms(1200, "2027-01-01"));

        enterHours("2027-01", 1);
        savedTogether(RecordType.PAYROLL, sara.id(), "monthly_payroll", "extraHours",
                "/api/payroll/months/2027-01/" + sara.id(), hours(2), hours(3));

        long cleaning = post(admin, "/api/services", cleaning(1000)).ok().id();
        savedTogether(RecordType.SERVICE, cleaning, "catalog_item", "defaultPrice", "/api/services/" + cleaning,
                cleaning(1100), cleaning(1200));

        long plan = post(admin, "/api/patients/" + patient() + "/plans", Map.of("description", "1000")).ok().id();
        savedTogether(RecordType.PLAN, plan, "treatment_plan", "description", "/api/plans/" + plan,
                Map.of("description", "1100", "status", "ACTIVE"), Map.of("description", "1200", "status", "ACTIVE"));

        savedTogether(RecordType.SETTINGS, 1, "clinic_settings", "pendingTooLongHours", "/api/settings",
                settingsWarningAfter(3), settingsWarningAfter(4));
    }

    private static Map<String, Object> cleaning(int price) {
        return Map.of("nameAr", "تنظيف", "nameEn", "Cleaning", "defaultPrice", price, "defaultMinutes", 30, "active", true);
    }

    private static Map<String, Object> settingsWarningAfter(int hours) {
        return Map.of("clinicName", "My Clinic", "currency", "EGP", "defaultLanguage", "ar", "overtimeMultiplier", 1,
                "pendingTooLongHours", hours, "lateCancellationHours", 2);
    }

    // ----- every kind of record -----

    @Test
    void theHistoryOfASupply() {
        long gloves = addGloves();
        put(dentist, "/api/supplies/" + gloves, Map.of("name", "Latex gloves", "unit", "pair", "lowStockLimit", 7.5,
                "active", false)).ok();
        var history = history(RecordType.SUPPLY, gloves);
        assertThat(entry(history, 0, "before")).isEqualTo("{active=true, lowStockLimit=5, name=Gloves, unit=box}");
        assertThat(entry(history, 0, "after")).isEqualTo("{active=false, lowStockLimit=7.5, name=Latex gloves, unit=pair}");
    }

    @Test
    void theHistoryOfTheSalaryTerms() {
        setTerms(6000, "2026-01-01");
        setTerms(7000, "2027-01-01");
        var history = history(RecordType.SALARY_TERMS, sara.id());
        assertThat(entry(history, 0, "before")).isEqualTo("{effectiveFrom=2026-01-01, monthlySalary=6000}");
        assertThat(entry(history, 0, "after")).isEqualTo("{effectiveFrom=2027-01-01, monthlySalary=7000}");
        assertThat(entry(history, 1, "before")).isEqualTo("null");
        assertThat(entry(history, 1, "after"))
                .isEqualTo("{daysPerWeek=4, effectiveFrom=2026-01-01, hoursPerDay=5, monthlySalary=6000}");
    }

    /** A raise for February is planned. Then January turns out to be wrong. That changes what Sara gets, so it is kept. */
    @Test
    void aCorrectionBeforeAPlannedRaiseIsNotSilent() {
        setTerms(6000, "2026-01-01");
        setTerms(8000, "2027-02-01");
        setTerms(6500, "2027-01-01");
        var history = history(RecordType.SALARY_TERMS, sara.id());
        assertThat(history.<List<?>>at("$")).hasSize(3);
        assertThat(entry(history, 0, "before")).isEqualTo("{effectiveFrom=2026-01-01, monthlySalary=6000}");
        assertThat(entry(history, 0, "after")).isEqualTo("{effectiveFrom=2027-01-01, monthlySalary=6500}");
    }

    @Test
    void theHistoryOfAPayrollSaysWhichMonth() {
        setTerms(10_000, "2026-01-01");
        enterHours("2026-12", 6);
        enterHours("2027-01", 2);
        enterHours("2026-12", 0);
        var history = history(RecordType.PAYROLL, sara.id());
        assertThat(entry(history, 2, "before")).isEqualTo("{extraHours=0, finalSalary=10000, month=2026-12}");
        assertThat(entry(history, 2, "after")).isEqualTo("{extraHours=6, finalSalary=10692.31, month=2026-12}");
        assertThat(entry(history, 1, "after")).isEqualTo("{extraHours=2, finalSalary=10230.77, month=2027-01}");
        assertThat(entry(history, 0, "after")).isEqualTo("{extraHours=0, finalSalary=10000, month=2026-12}");
    }

    @Test
    void theHistoryOfAnExpense() {
        long paint = post(dentist, "/api/expenses/months/2027-01", Map.of("name", "Paint", "amount", 300)).ok().id();
        put(dentist, "/api/expenses/" + paint, Map.of("name", "Paint", "amount", 310.5)).ok();
        var history = history(RecordType.EXPENSE, paint);
        assertThat(entry(history, 0, "before")).isEqualTo("{amount=300}");
        assertThat(entry(history, 0, "after")).isEqualTo("{amount=310.5}");
        assertThat(entry(history, 1, "after")).isEqualTo("{amount=300, name=Paint, recurring=false}");
    }

    @Test
    void theHistoryOfAMonthlyCost() {
        long rent = post(dentist, "/api/expenses/recurring", monthlyCost(12_000)).ok().id();
        put(dentist, "/api/expenses/recurring/" + rent, Map.of("name", "Rent", "usualAmount", 12_000, "active", false)).ok();
        clock.set("2027-03-10T09:00");
        put(dentist, "/api/expenses/recurring/" + rent, monthlyCost(12_000)).ok();
        var history = history(RecordType.RECURRING_EXPENSE, rent);
        assertThat(entry(history, 2, "after")).isEqualTo("{active=true, from=2027-01, name=Rent, usualAmount=12000}");
        assertThat(entry(history, 1, "after")).isEqualTo("{active=false}");
        assertThat(entry(history, 0, "before")).isEqualTo("{active=false, from=2027-01}");
        assertThat(entry(history, 0, "after")).isEqualTo("{active=true, from=2027-03}");
    }

    @Test
    void theHistoryOfAVisitKeepsRemovedTreatments() {
        long filling = post(admin, "/api/services", service("Filling", 500)).ok().id();
        long visit = visitInTreatment(filling);
        long treatment = addTreatment(visit, filling, "36");
        put(dentist, "/api/treatments/" + treatment, treatment(filling, "36", "came back with pain")).ok();
        put(dentist, "/api/treatments/" + treatment, treatment(filling, null, "came back with pain")).ok();
        assertThat(delete(dentist, "/api/treatments/" + treatment).status()).isEqualTo(204);

        String name = "service={nameAr=كشف, nameEn=Filling}";
        var history = history(RecordType.VISIT, visit);
        assertThat(entry(history, 3, "before")).isEqualTo("null");
        assertThat(entry(history, 3, "after")).isEqualTo("{bookingId=" + visit + ", notes=, recordedByName=Mona, "
                + name + ", serviceId=" + filling + ", tooth=36}");
        assertThat(entry(history, 2, "before")).as("says which treatment").isEqualTo("{notes=, " + name + ", tooth=36}");
        assertThat(entry(history, 2, "after")).isEqualTo("{notes=came back with pain, " + name + ", tooth=36}");
        assertThat(entry(history, 1, "after")).isEqualTo("{" + name + ", tooth=null}");
        assertThat(entry(history, 0, "before")).contains("notes=came back with pain", name, "tooth=null");
        assertThat(entry(history, 0, "after")).isEqualTo("null");
    }

    @Test
    void theHistoryOfAPlan() {
        long plan = post(dentist, "/api/patients/" + patient() + "/plans", Map.of("description", "Braces")).ok().id();
        put(dentist, "/api/plans/" + plan, Map.of("description", "Braces", "status", "DONE")).ok();
        var history = history(RecordType.PLAN, plan);
        assertThat(entry(history, 0, "before")).isEqualTo("{status=ACTIVE}");
        assertThat(entry(history, 0, "after")).isEqualTo("{status=DONE}");
    }

    @Test
    void theHistoryOfTheSettings() {
        put(admin, "/api/settings", Map.of("clinicName", "My Clinic", "currency", "EGP", "defaultLanguage", "ar",
                "overtimeMultiplier", 1.5, "pendingTooLongHours", 2, "lateCancellationHours", 2)).ok();
        var history = history(RecordType.SETTINGS, 1);
        assertThat(entry(history, 0, "before")).isEqualTo("{overtimeMultiplier=1}");
        assertThat(entry(history, 0, "after")).isEqualTo("{overtimeMultiplier=1.5}");
    }

    @Test
    void theHistoryOfAReceipt() {
        long receipt = receiptPaidAndCancelled();
        var history = history(RecordType.RECEIPT, receipt);
        assertThat(history.<List<?>>at("$")).as("saving the same twice counts once").hasSize(3);
        assertThat(entry(history, 2, "before")).contains("discountType=NONE", "total=500", "price=500", "nameEn=Filling");
        assertThat(entry(history, 2, "after")).contains("discountAmount=40", "discountType=PERCENT", "discountValue=10",
                "price=400", "priceChangedByName=Sara", "subtotal=400", "taxAmount=50.4", "taxRatePercent=14", "total=410.4");
        assertThat(entry(history, 1, "after")).isEqualTo("{issuedAt=2027-01-04T07:00:00Z, issuedById=" + sara.id()
                + ", issuedByName=Sara, method=CASH, number=00001, status=PAID}");
        assertThat(entry(history, 0, "after")).isEqualTo("{cancelReason=Wrong patient, status=CANCELLED}");
    }

    @Test
    void theDialogHasAWordForEveryValue() {
        receiptPaidAndCancelled(); // also a new service and a new treatment
        long plan = post(dentist, "/api/patients/" + patient() + "/plans", Map.of("description", "Braces")).ok().id();
        put(dentist, "/api/plans/" + plan, Map.of("description", "Braces, 2 years", "status", "DONE")).ok();
        put(dentist, "/api/supplies/" + addGloves(), Map.of("name", "Latex gloves", "unit", "pair", "lowStockLimit", 7,
                "active", false)).ok();
        setTerms(6000, "2027-01-01");
        put(dentist, "/api/payroll/months/2027-01/" + sara.id(), Map.of("extraHours", 2, "missingHours", 1)).ok();
        post(dentist, "/api/expenses/months/2027-01", Map.of("name", "Paint", "amount", 300)).ok();
        post(dentist, "/api/expenses/recurring", monthlyCost(12_000)).ok();

        var names = jdbc.queryForList("""
                select distinct jsonb_object_keys(side) from audit_entry
                cross join lateral (values (before), (after)) sides(side) where side is not null""", String.class);
        assertThat(jdbc.queryForList("select distinct record_type from audit_entry", String.class))
                .containsExactlyInAnyOrder("SERVICE", "VISIT", "PLAN", "RECEIPT", "SUPPLY", "SALARY_TERMS", "PAYROLL",
                        "EXPENSE", "RECURRING_EXPENSE");
        assertThat(names).filteredOn(name -> !name.endsWith("Id")).as("the dialog skips the ids")
                .isSubsetOf(WORDS_OF_THE_DIALOG);
    }

    // ----- helpers: requests -----

    private static Map<String, Object> service(String name, Object price) {
        return Map.of("nameAr", "كشف", "nameEn", name, "defaultPrice", price, "defaultMinutes", 30, "active", true);
    }

    private static Map<String, Object> supply(String name, Object limit) {
        return Map.of("name", name, "unit", "box", "lowStockLimit", limit, "active", true);
    }

    private static Map<String, Object> monthlyCost(Object usualAmount) {
        return Map.of("name", "Rent", "usualAmount", usualAmount, "active", true);
    }

    private static Map<String, Object> terms(Object salary, String from) {
        return Map.of("monthlySalary", salary, "daysPerWeek", 4, "hoursPerDay", 5, "effectiveFrom", from);
    }

    private static Map<String, Object> hours(Object extra) {
        return Map.of("extraHours", extra, "missingHours", 0);
    }

    private static Map<String, Object> treatment(long serviceId, String tooth, String notes) {
        var body = new HashMap<String, Object>(Map.of("serviceId", serviceId, "notes", notes));
        body.put("tooth", tooth);
        return body;
    }

    private long addGloves() {
        return post(dentist, "/api/supplies", supply("Gloves", 5)).ok().id();
    }

    private void setTerms(Object salary, String from) {
        put(dentist, "/api/payroll/terms/" + sara.id(), terms(salary, from)).ok();
    }

    private void enterHours(String month, Object extra) {
        put(dentist, "/api/payroll/months/" + month + "/" + sara.id(), hours(extra)).ok();
    }

    private long patient() {
        return post(sara, "/api/patients", Map.of("fullName", "Omar Ali", "phone", "0100")).ok().id();
    }

    private long visitInTreatment(long service) {
        long visit = post(sara, "/api/bookings/walk-in", Map.of("patientId", patient(), "dentistId", dentist.id(),
                "serviceId", service, "minutes", 30)).ok().id();
        post(sara, "/api/visits/" + visit + "/start").ok();
        return visit;
    }

    private long addTreatment(long visit, long service, String tooth) {
        return post(dentist, "/api/visits/" + visit + "/treatments", treatment(service, tooth, "")).ok().id();
    }

    /** 500 becomes 400, minus 10%, plus 14% tax: 410.40. */
    private long receiptPaidAndCancelled() {
        long filling = post(admin, "/api/services", service("Filling", 500)).ok().id();
        long visit = visitInTreatment(filling);
        addTreatment(visit, filling, "36");
        var draft = post(sara, "/api/receipts", Map.of("bookingId", visit)).ok();
        String url = "/api/receipts/" + draft.id();
        int line = draft.at("$.lines[0].id");
        var edit = Map.of("lines", List.of(Map.of("id", line, "price", 400)), "discountType", "PERCENT",
                "discountValue", 10, "taxRatePercent", 14);
        put(sara, url, edit).ok();
        put(sara, url, edit).ok();
        post(sara, url + "/issue", Map.of("method", "CASH", "total", 410.4)).ok();
        post(sara, url + "/cancel", Map.of("reason", "Wrong patient")).ok();
        return draft.id();
    }

    // ----- helpers: history -----

    private Answer history(RecordType type, long id) {
        return get(admin, "/api/audit?type=" + type + "&recordId=" + id).ok();
    }

    private int entries(RecordType type, long id) {
        return history(type, id).<List<?>>at("$").size();
    }

    /** One side of an entry as text, in the order of the alphabet and without zeros at the end of numbers. */
    private static String entry(Answer history, int index, String side) {
        return String.valueOf(readable(history.at("$[" + index + "]." + side)));
    }

    private static Object readable(Object value) {
        return switch (value) {
            case null -> null;
            case Map<?, ?> map -> {
                var sorted = new LinkedHashMap<Object, Object>();
                map.entrySet().stream().sorted((a, b) -> a.getKey().toString().compareTo(b.getKey().toString()))
                        .forEach(e -> sorted.put(e.getKey(), readable(e.getValue())));
                yield sorted;
            }
            case List<?> list -> list.stream().map(AuditIntegrationTest::readable).toList();
            case Number number -> new BigDecimal(number.toString()).stripTrailingZeros().toPlainString();
            default -> value;
        };
    }

    /** Two requests at the same moment. Whoever is second must have seen what the first one saved. */
    private void savedTogether(RecordType type, long id, String table, String field, String url, Object one, Object other) {
        AtTheSameTime.sendWhileHeld("select 1 from " + table + " for update", jdbc, transaction,
                List.of(() -> put(admin, url, one), () -> put(admin, url, other))).forEach(Answer::ok);
        var history = history(type, id);
        assertThat(history.number("$[0].before." + field)).as(type + " " + history.body())
                .isEqualByComparingTo(history.number("$[1].after." + field));
    }

    /** The table refuses what breaks this rule, for as long as {@code action} runs. */
    private void withRule(String table, String rule, Runnable action) {
        jdbc.execute("alter table " + table + " add constraint for_this_test check (" + rule + ")");
        try {
            action.run();
        } finally {
            jdbc.execute("alter table " + table + " drop constraint for_this_test");
        }
    }
}
