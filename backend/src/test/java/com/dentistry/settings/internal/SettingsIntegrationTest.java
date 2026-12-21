package com.dentistry.settings.internal;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dentistry.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Uses Spring Security's test users (with(user(...))) so this module's tests don't depend on
 * the identity module's internals.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SettingsIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void resetToSeed() {
        jdbc.update("""
                update clinic_settings set clinic_name = 'My Clinic', currency = 'EGP', default_language = 'ar',
                  overtime_multiplier = 1.00, pending_too_long_hours = 2, late_cancellation_hours = 2 where id = 1""");
    }

    static String settings(String multiplier, String currency, int pendingHours) {
        return """
                {"clinicName":"Smile Clinic","currency":"%s","defaultLanguage":"en",
                 "overtimeMultiplier":%s,"pendingTooLongHours":%d,"lateCancellationHours":3}"""
                .formatted(currency, multiplier, pendingHours);
    }

    ResultActions putAsAdmin(String json) throws Exception {
        return mvc.perform(put("/api/settings").with(csrf()).with(user("boss").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    void anyLoggedInUserReadsSeededSettings() throws Exception {
        mvc.perform(get("/api/settings").with(user("sara").roles("ASSISTANT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clinicName").value("My Clinic"))
                .andExpect(jsonPath("$.currency").value("EGP"))
                .andExpect(jsonPath("$.defaultLanguage").value("ar"))
                .andExpect(jsonPath("$.overtimeMultiplier").value(1.0))
                .andExpect(jsonPath("$.pendingTooLongHours").value(2))
                .andExpect(jsonPath("$.lateCancellationHours").value(2));
    }

    @Test
    void anonymousCannotReadSettings() throws Exception {
        mvc.perform(get("/api/settings")).andExpect(status().isUnauthorized());
    }

    @Test
    void onlyAdminUpdates() throws Exception {
        mvc.perform(put("/api/settings").with(csrf()).with(user("dr").roles("DENTIST"))
                        .contentType(MediaType.APPLICATION_JSON).content(settings("1.50", "USD", 4)))
                .andExpect(status().isForbidden());

        putAsAdmin(settings("1.50", "USD", 4))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currency").value("USD"));

        mvc.perform(get("/api/settings").with(user("sara").roles("ASSISTANT")))
                .andExpect(jsonPath("$.clinicName").value("Smile Clinic"))
                .andExpect(jsonPath("$.defaultLanguage").value("en"))
                .andExpect(jsonPath("$.overtimeMultiplier").value(1.5))
                .andExpect(jsonPath("$.pendingTooLongHours").value(4))
                .andExpect(jsonPath("$.lateCancellationHours").value(3));
    }

    @Test
    void multiplierBelowOneRejected() throws Exception {
        putAsAdmin(settings("0.50", "EGP", 2))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("validation_failed"));
    }

    @Test
    void multiplierAboveFiveRejected() throws Exception {
        putAsAdmin(settings("5.01", "EGP", 2))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("validation_failed"));
    }

    @Test
    void lowercaseCurrencyRejected() throws Exception {
        putAsAdmin(settings("1.00", "egp", 2))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("validation_failed"));
    }

    @Test
    void negativeHoursRejected() throws Exception {
        putAsAdmin(settings("1.00", "EGP", -1))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("validation_failed"));
    }
}
