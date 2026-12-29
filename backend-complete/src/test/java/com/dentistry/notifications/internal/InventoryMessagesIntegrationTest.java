package com.dentistry.notifications.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.dentistry.identity.Role;
import com.dentistry.scheduling.BookingApiTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Supplies and instruments are the work of dentists and assistants, so only they are told. */
class InventoryMessagesIntegrationTest extends BookingApiTest {

    @Test
    void lowStockIsToldOnceWhenTheLimitIsCrossed() {
        Person salma = person("salma", List.of(Role.DENTIST, Role.ASSISTANT));
        long gloves = post(karim, "/api/supplies", Map.of("name", "Gloves", "unit", "box", "lowStockLimit", 5,
                "active", true, "quantity", 10)).ok().id();

        use(gloves, 5); // exactly the limit is still enough
        messagesHaveArrived();
        assertThat(messages()).isZero();

        use(gloves, 2.5);
        use(gloves, 1);

        for (Person who : List.of(mona, youssef, karim, salma)) {
            assertThat(bellOf(who).<List<String>>at("$[*].type")).containsExactly("LOW_STOCK");
            assertThat(bellOf(who).<Map<String, String>>at("$[0].params"))
                    .isEqualTo(Map.of("item", "Gloves", "quantity", "2.5", "unit", "box"));
        }
        assertThat(messages()).isEqualTo(4);
    }

    /** "10", not "10.00" and not "1E+1". */
    @Test
    void aRoundQuantityIsWrittenLikeAPersonWould() {
        long gloves = post(karim, "/api/supplies", Map.of("name", "Gloves", "unit", "box", "lowStockLimit", 20,
                "active", true, "quantity", 20)).ok().id();
        use(gloves, 10);
        assertThat(bellOf(karim).<String>at("$[0].params.quantity")).isEqualTo("10");
    }

    @Test
    void aBrokenInstrumentIsTold() {
        long lamp = post(karim, "/api/instruments", Map.of("name", "Lamp")).ok().id();
        status(lamp, "IN_STERILIZATION");
        messagesHaveArrived();
        assertThat(messages()).isZero();

        status(lamp, "BROKEN");

        for (Person who : List.of(mona, youssef, karim)) {
            assertThat(bellOf(who).<List<String>>at("$[*].type")).containsExactly("INSTRUMENT_BROKEN");
            assertThat(bellOf(who).<Map<String, String>>at("$[0].params")).isEqualTo(Map.of("item", "Lamp"));
        }
        assertThat(messages()).isEqualTo(3);
    }

    private void use(long supply, double quantity) {
        post(karim, "/api/supplies/" + supply + "/use", Map.of("quantity", quantity)).ok();
    }

    private void status(long instrument, String status) {
        put(karim, "/api/instruments/" + instrument + "/status", Map.of("status", status)).ok();
    }

    private long messages() {
        return jdbc.queryForObject("select count(*) from notification", Long.class);
    }
}
