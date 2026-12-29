package com.dentistry.settings.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import com.dentistry.Answer;
import com.dentistry.ApiTest;
import com.dentistry.identity.Permission;
import com.dentistry.identity.Role;
import com.dentistry.settings.ClinicClock;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;

class SettingsIntegrationTest extends ApiTest {

    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 1, 2, 3, 4, 5, 6, 7, 8};

    @Autowired ClinicClock clinicClock;
    Person admin;
    Person assistant;

    @BeforeEach
    void setUp() {
        admin = person("boss", Role.ADMIN);
        assistant = person("sara", Role.ASSISTANT);
    }

    static Map<String, Object> settings(String field, Object value) {
        var all = new HashMap<String, Object>(Map.of("clinicName", "Smile Clinic", "currency", "USD",
                "defaultLanguage", "en", "overtimeMultiplier", 1.5, "pendingTooLongHours", 4, "lateCancellationHours", 3));
        if (field != null) all.put(field, value);
        return all;
    }

    @Test
    void anyLoggedInUserReadsSeededSettings() {
        var s = get(assistant, "/api/settings").ok();
        assertThat(s.<String>at("$.clinicName")).isEqualTo("My Clinic");
        assertThat(s.<String>at("$.currency")).isEqualTo("EGP");
        assertThat(s.<String>at("$.defaultLanguage")).isEqualTo("ar");
        assertThat(s.number("$.overtimeMultiplier")).isEqualByComparingTo("1");
        assertThat(s.<Integer>at("$.pendingTooLongHours")).isEqualTo(2);
        assertThat(s.<String>at("$.timeZone")).isEqualTo("Africa/Cairo");
        assertThat(s.<Boolean>at("$.hasLogo")).isFalse();
        get(null, "/api/settings").refused(401, "not_authenticated");
    }

    @Test
    void onlyAdminUpdates() {
        put(person("dr", Role.DENTIST, Permission.values()), "/api/settings", settings(null, null)).refused(403, "forbidden");

        put(admin, "/api/settings", settings(null, null)).ok();

        var s = get(assistant, "/api/settings");
        assertThat(s.<String>at("$.clinicName")).isEqualTo("Smile Clinic");
        assertThat(s.number("$.overtimeMultiplier")).isEqualByComparingTo("1.5");
        assertThat(s.<String>at("$.timeZone")).isEqualTo("Africa/Cairo"); // not sent, so it stays
    }

    @Test
    void valuesOutsideTheLimitsAreRefused() {
        Map<String, Object> bad = Map.of("overtimeMultiplier", 0.5, "currency", "egp", "pendingTooLongHours", -1,
                "clinicName", " ", "timeZone", "Cairo");
        bad.forEach((field, value) -> put(admin, "/api/settings", settings(field, value)).refused(400, "validation_failed"));
        put(admin, "/api/settings", settings("overtimeMultiplier", 5.01)).refused(400, "validation_failed");
        put(admin, "/api/settings", settings("overtimeMultiplier", 1.255)).refused(400, "validation_failed");
        put(admin, "/api/settings", settings("timeZone", "+02:00")).refused(400, "validation_failed");
    }

    @Test
    void theClockFollowsTheTimeZone() {
        assertThat(clinicClock.now()).isEqualTo("2027-01-04T09:00");
        put(admin, "/api/settings", settings("timeZone", "Asia/Dubai")).ok();
        assertThat(clinicClock.now()).isEqualTo("2027-01-04T11:00");
    }

    /** Egypt is 2 hours ahead of UTC in winter and 3 in summer. */
    @Test
    void theClockKnowsSummerTime() {
        clock.set("2027-07-05T09:00");
        assertThat(clinicClock.instant()).isEqualTo("2027-07-05T06:00:00Z");
        assertThat(clinicClock.now()).isEqualTo("2027-07-05T09:00");
    }

    @Test
    void logo() {
        get(assistant, "/api/settings/logo").refused(404, "not_found");
        upload(assistant, PNG).refused(403, "forbidden");
        upload(admin, "<svg onload=alert(1)>".getBytes()).refused(400, "validation_failed");

        assertThat(upload(admin, PNG).status()).isEqualTo(204);

        var logo = get(assistant, "/api/settings/logo").ok().response();
        assertThat(logo.getContentType()).isEqualTo("image/png");
        assertThat(logo.getContentAsByteArray()).isEqualTo(PNG);
        assertThat(get(assistant, "/api/settings").<Boolean>at("$.hasLogo")).isTrue();
        // Saving the other settings leaves the logo alone.
        assertThat(put(admin, "/api/settings", settings(null, null)).ok().<Boolean>at("$.hasLogo")).isTrue();
    }

    private Answer upload(Person who, byte[] picture) {
        return send(who, multipart(HttpMethod.PUT, "/api/settings/logo")
                .file(new MockMultipartFile("file", "logo.png", "image/png", picture)));
    }
}
