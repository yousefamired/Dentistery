package com.dentistry.catalog.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.dentistry.Answer;
import com.dentistry.ApiTest;
import com.dentistry.identity.Permission;
import com.dentistry.identity.Role;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The price list. */
class CatalogIntegrationTest extends ApiTest {

    Person admin;
    Person assistant;

    @BeforeEach
    void setUp() {
        admin = person("boss", Role.ADMIN);
        assistant = person("karim", Role.ASSISTANT);
    }

    /** A good request with one field changed. */
    static Map<String, Object> service(String field, Object value) {
        var all = new HashMap<String, Object>(Map.of("nameAr", "حشو", "nameEn", "Filling", "defaultPrice", 800,
                "defaultMinutes", 45, "active", true));
        all.put(field, value);
        return all;
    }

    static Map<String, Object> named(String nameEn) {
        return service("nameEn", nameEn);
    }

    Answer add(Map<String, Object> service) {
        return post(admin, "/api/services", service);
    }

    @Test
    void everybodyWhoIsLoggedInReadsTheList() {
        long id = add(named("Filling")).ok().id();

        var list = get(assistant, "/api/services").ok();

        assertThat(list.<List<?>>at("$")).hasSize(1);
        assertThat(list.number("$[0].id")).isEqualByComparingTo(String.valueOf(id));
        assertThat(list.<String>at("$[0].nameAr")).isEqualTo("حشو");
        assertThat(list.<String>at("$[0].nameEn")).isEqualTo("Filling");
        assertThat(list.number("$[0].defaultPrice")).isEqualByComparingTo("800");
        assertThat(list.<Integer>at("$[0].defaultMinutes")).isEqualTo(45);
        assertThat(list.<Boolean>at("$[0].active")).isTrue();
        get(null, "/api/services").refused(401, "not_authenticated");
    }

    @Test
    void theListIsInTheOrderOfAddingAndKeepsInactiveServices() {
        long first = add(named("Whitening")).id();
        add(named("Check-up"));

        put(admin, "/api/services/" + first, service("active", false)).ok();

        assertThat(get(assistant, "/api/services").<List<Boolean>>at("$[*].active")).containsExactly(false, true);
    }

    @Test
    void onlyPeopleWithTheRightChangeThePriceList() {
        long id = add(named("Filling")).id();
        var dentist = person("mona", Role.DENTIST, Permission.FINANCE_VIEW, Permission.PAYROLL_MANAGE,
                Permission.STAFF_SCHEDULE_MANAGE);
        for (Person who : List.of(dentist, assistant, person("sara", Role.RECEPTIONIST))) {
            post(who, "/api/services", named("New")).refused(403, "forbidden");
            put(who, "/api/services/" + id, named("New")).refused(403, "forbidden");
        }

        var allowed = person("nour", Role.RECEPTIONIST, Permission.PRICE_LIST_MANAGE);
        assertThat(post(allowed, "/api/services", named("New")).status()).isEqualTo(201);
        assertThat(put(allowed, "/api/services/" + id, named("Better")).ok().<String>at("$.nameEn")).isEqualTo("Better");
    }

    @Test
    void aPriceHasTwoDecimalsRoundedHalfUp() {
        assertThat(add(service("defaultPrice", "99.995")).number("$.defaultPrice")).isEqualByComparingTo("100");
        assertThat(add(service("defaultPrice", "99.994")).number("$.defaultPrice")).isEqualByComparingTo("99.99");
    }

    @Test
    void theLastGoodValuesAreAccepted() {
        add(service("defaultPrice", 0)).ok();
        add(service("defaultPrice", 10_000_000)).ok();
        add(service("defaultMinutes", 5)).ok();
        add(service("defaultMinutes", 480)).ok();
        add(named("x".repeat(120))).ok();
    }

    @Test
    void valuesOutsideTheLimitsAreRefused() {
        long id = add(named("Filling")).id();
        Map<String, List<?>> wrong = Map.of(
                "nameAr", Arrays.asList(null, "", "  ", "س".repeat(121)),
                "nameEn", Arrays.asList(null, "", "  ", "x".repeat(121)),
                "defaultPrice", Arrays.asList(null, -0.01, 10_000_000.01, "cheap"),
                "defaultMinutes", Arrays.asList(null, 4, 481),
                "active", Arrays.asList((Object) null));
        wrong.forEach((field, values) -> values.forEach(value -> {
            add(service(field, value)).refused(400, "validation_failed");
            put(admin, "/api/services/" + id, service(field, value)).refused(400, "validation_failed");
        }));
        assertThat(get(admin, "/api/services").<List<?>>at("$")).hasSize(1);
    }

    @Test
    void aServiceThatDoesNotExistCannotBeChanged() {
        put(admin, "/api/services/99", named("Filling")).refused(404, "not_found");
    }

    @Test
    void theHistoryKeepsOnlyWhatChanged() {
        long id = add(service("defaultPrice", 800)).id();
        put(admin, "/api/services/" + id, service("defaultPrice", 900)).ok();

        var history = get(admin, "/api/audit?type=SERVICE&recordId=" + id).ok();

        assertThat(history.<List<?>>at("$")).hasSize(2);
        assertThat(history.<Map<String, ?>>at("$[0].before")).containsOnlyKeys("defaultPrice");
        assertThat(history.number("$[0].before.defaultPrice")).isEqualByComparingTo("800");
        assertThat(history.<Map<String, ?>>at("$[0].after")).containsOnlyKeys("defaultPrice");
        assertThat(history.number("$[0].after.defaultPrice")).isEqualByComparingTo("900");
        assertThat(history.<String>at("$[0].changedByName")).isEqualTo("Boss");
        assertThat(history.<Object>at("$[1].before")).isNull();
        assertThat(history.<String>at("$[1].after.nameEn")).isEqualTo("Filling");
    }

    @Test
    void savingWithoutAChangeLeavesNoHistory() {
        long id = add(service("defaultPrice", 800)).id();
        put(admin, "/api/services/" + id, service("defaultPrice", "800.00")).ok();
        assertThat(get(admin, "/api/audit?type=SERVICE&recordId=" + id).<List<?>>at("$")).hasSize(1);
    }
}
