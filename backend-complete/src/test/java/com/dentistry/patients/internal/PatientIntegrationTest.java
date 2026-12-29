package com.dentistry.patients.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.dentistry.Answer;
import com.dentistry.ApiTest;
import com.dentistry.identity.Role;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Adding, finding and changing patients. */
class PatientIntegrationTest extends ApiTest {

    Person receptionist;

    @BeforeEach
    void setUp() {
        receptionist = person("sara", Role.RECEPTIONIST);
    }

    /** A good request with one field changed. */
    static Map<String, Object> patient(String field, Object value) {
        var all = new HashMap<String, Object>(Map.of("fullName", "Omar Ali", "phone", "0100 555 1234"));
        all.put(field, value);
        return all;
    }

    long add(String fullName, String phone) {
        return post(receptionist, "/api/patients", Map.of("fullName", fullName, "phone", phone)).ok().id();
    }

    long addWithAlerts(String... alerts) {
        return post(receptionist, "/api/patients", patient("alerts", List.of(alerts))).ok().id();
    }

    Answer changeAlerts(long id, List<String> alerts) {
        return put(receptionist, "/api/patients/" + id + "/alerts", Collections.singletonMap("alerts", alerts));
    }

    /** As a parameter and not inside the address, because of + and Arabic letters. */
    List<String> find(String text) {
        return send(receptionist, MockMvcRequestBuilders.request(HttpMethod.GET, "/api/patients").param("search", text))
                .ok().at("$[*].fullName");
    }

    // ----- adding and changing -----

    @Test
    void aNewPatientIsKeptAsTyped() {
        long id = post(receptionist, "/api/patients", Map.of("fullName", "  أحمد علي ", "phone", " +20 100 555 1234 ",
                "birthDate", "1990-05-20", "notes", "Comes with his son", "alerts", List.of("Penicillin"))).ok().id();

        var p = get(receptionist, "/api/patients/" + id).ok();

        assertThat(p.<String>at("$.fullName")).isEqualTo("أحمد علي");
        assertThat(p.<String>at("$.phone")).isEqualTo("+20 100 555 1234");
        assertThat(p.<String>at("$.birthDate")).isEqualTo("1990-05-20");
        assertThat(p.<String>at("$.notes")).isEqualTo("Comes with his son");
        assertThat(p.<List<String>>at("$.alerts")).containsExactly("Penicillin");
    }

    @Test
    void onlyNameAndPhoneAreNeeded() {
        var p = post(receptionist, "/api/patients", Map.of("fullName", "Omar", "phone", "0100"));

        assertThat(p.status()).isEqualTo(201);
        assertThat(p.<Object>at("$.birthDate")).isNull();
        assertThat(p.<String>at("$.notes")).isEmpty();
        assertThat(p.<List<?>>at("$.alerts")).isEmpty();
    }

    @Test
    void assistantsLookButDoNotChange() {
        long id = add("Omar Ali", "0100");
        var assistant = person("karim", Role.ASSISTANT);

        assertThat(get(assistant, "/api/patients").ok().<List<?>>at("$")).hasSize(1);
        get(assistant, "/api/patients/" + id).ok();

        post(assistant, "/api/patients", patient("phone", "0100")).refused(403, "forbidden");
        put(assistant, "/api/patients/" + id, patient("phone", "0100")).refused(403, "forbidden");
        put(assistant, "/api/patients/" + id + "/alerts", Map.of("alerts", List.of())).refused(403, "forbidden");
        get(null, "/api/patients").refused(401, "not_authenticated");
    }

    @Test
    void dentistsAndTheAdminChangePatientsToo() {
        for (Person who : List.of(person("mona", Role.DENTIST), person("boss", Role.ADMIN))) {
            long id = post(who, "/api/patients", patient("phone", "0100")).ok().id();
            put(who, "/api/patients/" + id, patient("phone", "0111")).ok();
            put(who, "/api/patients/" + id + "/alerts", Map.of("alerts", List.of("Asthma"))).ok();
        }
    }

    @Test
    void aPatientWhoDoesNotExistIsNotFound() {
        get(receptionist, "/api/patients/99").refused(404, "not_found");
        put(receptionist, "/api/patients/99", patient("phone", "0100")).refused(404, "not_found");
        changeAlerts(99, List.of()).refused(404, "not_found");
    }

    @Test
    void valuesOutsideTheLimitsAreRefused() {
        long id = add("Omar Ali", "0100");
        Map<String, List<?>> wrong = Map.of(
                "fullName", Arrays.asList(null, "", "  ", "x".repeat(121)),
                "phone", Arrays.asList(null, "", "  ", "1".repeat(41)),
                "notes", List.of("x".repeat(2001)),
                "birthDate", List.of("1899-12-31", "2027-01-05", "2026-02-30", "yesterday"));
        wrong.forEach((field, values) -> values.forEach(value -> {
            post(receptionist, "/api/patients", patient(field, value)).refused(400, "validation_failed");
            put(receptionist, "/api/patients/" + id, patient(field, value)).refused(400, "validation_failed");
        }));
        assertThat(find("")).hasSize(1);
    }

    @Test
    void theLastGoodValuesAreAccepted() {
        post(receptionist, "/api/patients", patient("fullName", "ﷺ".repeat(120))).ok();
        post(receptionist, "/api/patients", patient("phone", "1".repeat(40))).ok();
        post(receptionist, "/api/patients", patient("notes", "x".repeat(2000))).ok();
        post(receptionist, "/api/patients", patient("birthDate", "1900-01-01")).ok();
        post(receptionist, "/api/patients", patient("birthDate", MONDAY)).ok();
    }

    /** At 00:30 in Cairo it is still yesterday in UTC, where the server's own clock runs. */
    @Test
    void aBabyBornTodayCanBeAddedRightAfterMidnight() {
        clock.set(TUESDAY + "T00:30");
        post(receptionist, "/api/patients", patient("birthDate", TUESDAY)).ok();
    }

    // ----- medical alerts -----

    @Test
    void alertsAreTrimmedAndEmptyLinesLeftOut() {
        long id = addWithAlerts(" Penicillin ", "", "  ", "Asthma");
        assertThat(get(receptionist, "/api/patients/" + id).<List<String>>at("$.alerts"))
                .containsExactly("Penicillin", "Asthma");
    }

    @Test
    void newAlertsReplaceTheOldOnesAndKeepTheirOrder() {
        long id = addWithAlerts("Penicillin", "Asthma", "Diabetes");

        changeAlerts(id, List.of("Diabetes", "Blood thinner", "Penicillin", "Pregnant")).ok();
        assertThat(get(receptionist, "/api/patients/" + id).<List<String>>at("$.alerts"))
                .containsExactly("Diabetes", "Blood thinner", "Penicillin", "Pregnant");

        changeAlerts(id, List.of()).ok();
        assertThat(get(receptionist, "/api/patients/" + id).<List<String>>at("$.alerts")).isEmpty();
    }

    @Test
    void changingTheDetailsLeavesTheAlertsAlone() {
        long id = addWithAlerts("Penicillin");
        var saved = put(receptionist, "/api/patients/" + id, patient("fullName", "Omar Hassan")).ok();
        assertThat(saved.<String>at("$.fullName")).isEqualTo("Omar Hassan");
        assertThat(saved.<List<String>>at("$.alerts")).containsExactly("Penicillin");
    }

    @Test
    void tooManyOrTooLongAlertsAreRefused() {
        long id = add("Omar Ali", "0100");
        changeAlerts(id, Collections.nCopies(50, "x".repeat(200))).ok();
        changeAlerts(id, Collections.nCopies(51, "x")).refused(400, "validation_failed");
        changeAlerts(id, List.of("x".repeat(2000))).refused(400, "validation_failed");
        changeAlerts(id, null).refused(400, "validation_failed");
        changeAlerts(id, Collections.singletonList(null)).refused(400, "validation_failed");
    }

    @Test
    void theAlertsAreInEverySearchResult() {
        addWithAlerts("Penicillin");
        assertThat(get(receptionist, "/api/patients").<List<String>>at("$[0].alerts")).containsExactly("Penicillin");
    }

    // ----- search -----

    @ParameterizedTest
    @ValueSource(strings = {"أحمد فاطمة منى", "احمد فاطمه مني", "إحمد", "ٱحمد", "أَحْمَد", "فاطمة", "فاطمه", "منى", "مني", "حمد فا"})
    void anArabicNameIsFoundHoweverItIsTyped(String typed) {
        add("أحمد فاطمة منى", "0100");
        add("سمير حسن", "0111");
        assertThat(find(typed)).containsExactly("أحمد فاطمة منى");
    }

    @Test
    void capitalLettersAndSpacesDoNotMatter() {
        add("Omar  Ali", "0100");
        assertThat(find(" oMAR ali ")).hasSize(1);
        assertThat(find("omarali")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0100 555 1234", "01005551234", "5551234", "00 55", "0100", "+20 100 555 1234", "+20100",
            "0020 100 555", "20 100 555", "201005551234", "٠١٠٠", "٥٥٥ ١٢٣٤"})
    void aPhoneIsFoundByAnyPartOfIt(String typed) {
        add("Omar", "+20 100 555 1234");
        add("Laila", "0122 777 8888");
        assertThat(find(typed)).containsExactly("Omar");
    }

    @ParameterizedTest
    @ValueSource(strings = {"٠١٠٠ ٥٥٥ ١٢٣٤", "+٢٠ ١٠٠ ٥٥٥ ١٢٣٤", "0020-100-555-1234"})
    void aPhoneIsFoundHoweverItWasSaved(String saved) {
        add("Omar", saved);
        assertThat(find("0100555")).containsExactly("Omar");
        assertThat(find("0100556")).isEmpty();
    }

    @Test
    void aNewNameAndPhoneAreFoundAndTheOldOnesAreNot() {
        long id = add("Omar", "0100");
        put(receptionist, "/api/patients/" + id, Map.of("fullName", "Hassan", "phone", "0122")).ok();
        assertThat(find("hassan")).hasSize(1);
        assertThat(find("0122")).hasSize(1);
        assertThat(find("omar")).isEmpty();
        assertThat(find("0100")).isEmpty();
    }

    @Test
    void signsHaveNoSpecialMeaning() {
        add("Omar", "0100");
        add("100% Laila_M", "0111");
        assertThat(find("%")).containsExactly("100% Laila_M");
        assertThat(find("a_m")).containsExactly("100% Laila_M");
        assertThat(find("a'b\\")).isEmpty();
    }

    @Test
    void theNewestFiftyComeFirst() {
        for (int i = 1; i <= 55; i++) add("Patient " + i, "0100");

        for (String text : List.of("", "  ", "patient", "0100")) {
            assertThat(find(text)).as(text).hasSize(50).startsWith("Patient 55", "Patient 54").endsWith("Patient 6");
        }
        assertThat(get(receptionist, "/api/patients").<List<?>>at("$")).hasSize(50);
    }
}
