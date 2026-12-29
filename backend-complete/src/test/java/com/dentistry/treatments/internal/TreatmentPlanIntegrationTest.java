package com.dentistry.treatments.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.dentistry.Answer;
import com.dentistry.VisitApiTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TreatmentPlanIntegrationTest extends VisitApiTest {

    private Answer add(Person who, String description) {
        return post(who, "/api/patients/" + omar + "/plans", Map.of("description", description));
    }

    private Answer change(Person who, long plan, String description, String status) {
        return put(who, "/api/plans/" + plan, Map.of("description", description, "status", status));
    }

    @Test
    void aNewPlanIsActiveAndSaysWhoMadeItAndWhen() {
        Answer plan = add(mona, "Braces, 12 visits").ok();

        assertThat(plan.<Map<String, Object>>at("$")).containsOnly(
                Map.entry("id", (int) plan.id()), Map.entry("dentistName", "Mona"),
                Map.entry("description", "Braces, 12 visits"), Map.entry("status", "ACTIVE"),
                Map.entry("createdAt", "2027-01-04T07:00:00Z"));
    }

    @Test
    void everybodyReadsThePlansNewestFirst() {
        add(mona, "Braces").ok();
        add(youssef, "Implant").ok();
        for (Person who : List.of(ahmed, mona, sara, karim)) {
            assertThat(get(who, "/api/patients/" + omar + "/plans").ok().<List<String>>at("$[*].description"))
                    .containsExactly("Implant", "Braces");
        }
        assertThat(get(sara, "/api/patients/" + patient("Nadia") + "/plans").ok().<List<?>>at("$")).isEmpty();
    }

    @Test
    void onlyDentistsAndTheAdminMakeAndChangePlans() {
        long plan = add(ahmed, "Braces").ok().id();
        for (Person who : List.of(sara, karim)) {
            add(who, "Braces").refused(403, "forbidden");
            change(who, plan, "Braces", "DONE").refused(403, "forbidden");
        }
        change(mona, plan, "Braces", "DONE").ok();
    }

    @Test
    void aPlanCanBeDoneOrStoppedAndStillBelongsToWhoMadeIt() {
        long plan = add(mona, "Braces").ok().id();
        for (String status : List.of("DONE", "STOPPED", "ACTIVE")) {
            Answer changed = change(youssef, plan, "Braces, upper only", status).ok();
            assertThat(changed.<String>at("$.status")).isEqualTo(status);
            assertThat(changed.<String>at("$.description")).isEqualTo("Braces, upper only");
            assertThat(changed.<String>at("$.dentistName")).isEqualTo("Mona");
        }
    }

    @Test
    void aPlanNeedsADescriptionAndAKnownStatus() {
        add(mona, "  ").refused(400, "validation_failed");
        add(mona, "x".repeat(2001)).refused(400, "validation_failed");
        long plan = add(mona, "Braces").ok().id();
        change(mona, plan, " ", "DONE").refused(400, "validation_failed");
        change(mona, plan, "Braces", "PAUSED").refused(400, "validation_failed");
        put(mona, "/api/plans/" + plan, Map.of("description", "Braces")).refused(400, "validation_failed");
    }

    @Test
    void whatDoesNotExistIsNotFound() {
        post(mona, "/api/patients/999/plans", Map.of("description", "Braces")).refused(404, "not_found");
        change(mona, 999, "Braces", "DONE").refused(404, "not_found");
    }

    @Test
    void everyChangeOfAPlanIsKept() {
        long plan = add(mona, "Braces").ok().id();
        change(youssef, plan, "Braces", "STOPPED").ok();
        change(youssef, plan, "Braces", "STOPPED").ok(); // nothing changed

        Answer changes = get(ahmed, "/api/audit?type=PLAN&recordId=" + plan).ok();
        assertThat(changes.<List<?>>at("$")).hasSize(1);
        assertThat(changes.<String>at("$[0].changedByName")).isEqualTo("Youssef");
        assertThat(changes.<Map<String, Object>>at("$[0].before")).containsOnly(Map.entry("status", "ACTIVE"));
        assertThat(changes.<Map<String, Object>>at("$[0].after")).containsOnly(Map.entry("status", "STOPPED"));
    }
}
