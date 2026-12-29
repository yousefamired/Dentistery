package com.dentistry;

import static org.assertj.core.api.Assertions.assertThat;

import com.dentistry.identity.Role;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Values that none of our screens would send. The answer must be a clear refusal: a 500 would mean that nobody thought
 * about it, and it fills the log with errors that are not bugs.
 */
class OddValuesTest extends ApiTest {

    Person admin;
    Person dentist;

    @BeforeEach
    void people() {
        admin = person("boss", Role.ADMIN);
        dentist = person("ahmed", Role.DENTIST);
    }

    @ParameterizedTest
    @ValueSource(strings = {"+999999999-12-31", "+300000-01-01", "0001-01-01"})
    void aDateFarAwayIsRefused(String date) {
        String day = date.replace("+", "%2B");
        refused(get(admin, "/api/calendar?from=" + day + "&to=" + day));
        refused(get(admin, "/api/free-times?dentistId=" + dentist.id() + "&date=" + day + "&minutes=30"));
        refused(get(admin, "/api/receipts?from=" + day + "&to=" + day));
    }

    /** PostgreSQL can't store the character with number zero. */
    @Test
    void aZeroCharacterIsRefused() {
        refused(post(admin, "/api/patients", "{\"fullName\": \"Omar\\u0000\", \"phone\": \"0100\"}"));
        assertThat(get(admin, "/api/patients").ok().<java.util.List<?>>at("$")).isEmpty();
    }

    @Test
    void aFractionIsNotCutOffToAWholeNumber() {
        var service = new LinkedHashMap<String, Object>(Map.of("nameAr", "كشف", "nameEn", "Check-up",
                "defaultPrice", 200, "defaultMinutes", 12.5, "active", true));
        refused(post(admin, "/api/services", service));

        service.put("defaultMinutes", 12);
        post(admin, "/api/services", service).ok();
    }

    /** More than two decimals is what a calculation in the browser may give, so it is rounded and not refused. */
    @Test
    void moneyIsRoundedToTwoDecimals() {
        var answer = post(admin, "/api/services", Map.of("nameAr", "كشف", "nameEn", "Check-up",
                "defaultPrice", 33.335, "defaultMinutes", 30, "active", true)).ok();
        assertThat(answer.<Number>at("$.defaultPrice").doubleValue()).isEqualTo(33.34);
    }

    private static void refused(Answer answer) {
        answer.refused(400, "validation_failed");
    }
}
