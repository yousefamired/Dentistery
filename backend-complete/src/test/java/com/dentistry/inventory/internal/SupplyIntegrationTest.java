package com.dentistry.inventory.internal;

import static java.util.Collections.nCopies;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.dentistry.Answer;
import com.dentistry.ApiTest;
import com.dentistry.AtTheSameTime;
import com.dentistry.identity.Permission;
import com.dentistry.identity.Role;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SupplyIntegrationTest extends ApiTest {

    Person assistant;
    Person dentist;

    @BeforeEach
    void setUp() {
        assistant = person("karim", Role.ASSISTANT);
        dentist = person("mona", Role.DENTIST);
    }

    /** Messages are written on another thread. None of them may arrive in the middle of the next test. */
    @AfterEach
    void waitForMessages() {
        await().until(() -> jdbc.queryForObject("select count(*) from event_publication", Integer.class) == 0);
    }

    // ----- who may do it -----

    @Test
    void dentistsAssistantsAndTheAdminManageSupplies() {
        for (Person who : List.of(assistant, dentist, person("boss", Role.ADMIN))) {
            long gloves = post(who, "/api/supplies", gloves(10)).ok().id();
            put(who, "/api/supplies/" + gloves, details("Gloves", "box", 5, true)).ok();
            post(who, "/api/supplies/" + gloves + "/use", quantity(1)).ok();
            post(who, "/api/supplies/" + gloves + "/restock", quantity(1)).ok();
            get(who, "/api/supplies/" + gloves + "/movements").ok();
            get(who, "/api/supplies").ok();
        }
    }

    @Test
    void aReceptionistHasNothingToDoWithSupplies() {
        long gloves = add(10);
        Person receptionist = person("sara", List.of(Role.RECEPTIONIST), Permission.PRICE_LIST_MANAGE);
        everyRequest(receptionist, gloves).forEach(answer -> answer.refused(403, "forbidden"));
        everyRequest(null, gloves).forEach(answer -> answer.refused(401, "not_authenticated"));
        assertThat(inStock(gloves)).isEqualByComparingTo("10");
    }

    // ----- stock -----

    @Test
    void aNewSupplyStartsWithItsFirstQuantity() {
        var added = post(assistant, "/api/supplies", gloves(20)).ok();
        assertThat(added.status()).isEqualTo(201);
        assertThat(added.<String>at("$.name")).isEqualTo("Gloves");
        assertThat(added.<String>at("$.unit")).isEqualTo("box");
        assertThat(added.number("$.quantity")).isEqualByComparingTo("20");
        assertThat(added.number("$.lowStockLimit")).isEqualByComparingTo("5");
        assertThat(added.<Boolean>at("$.low")).isFalse();
        assertThat(added.<Boolean>at("$.active")).isTrue();

        assertThat(changes(added.id())).containsExactly("20.00");
        assertThat(changes(add(0))).isEmpty();
    }

    @Test
    void everyMovementTellsWhoWhenAndWhy() {
        long gloves = add(20);
        clock.forward(Duration.ofHours(1));
        post(dentist, "/api/supplies/" + gloves + "/use", quantity(2.5, " root canal ")).ok();
        clock.forward(Duration.ofHours(1));
        var now = post(assistant, "/api/supplies/" + gloves + "/restock", quantity(4)).ok();

        assertThat(now.number("$.quantity")).isEqualByComparingTo("21.5");
        assertThat(changes(gloves)).containsExactly("4.00", "-2.50", "20.00");
        var movements = get(assistant, "/api/supplies/" + gloves + "/movements");
        assertThat(movements.<String>at("$[1].reason")).isEqualTo("root canal");
        assertThat(movements.<String>at("$[1].byName")).isEqualTo("Mona");
        assertThat(movements.<String>at("$[1].at")).isEqualTo("2027-01-04T08:00:00Z");
        assertThat(movements.<String>at("$[0].reason")).isEmpty();
    }

    @Test
    void stockNeverGoesBelowZero() {
        long gloves = add(5);
        use(gloves, 5.01).refused(409, "not_enough_stock");
        assertThat(use(gloves, 5).ok().number("$.quantity")).isEqualByComparingTo("0");
        use(gloves, 0.01).refused(409, "not_enough_stock");
        assertThat(changes(gloves)).containsExactly("-5.00", "5.00");
    }

    @Test
    void quantitiesAreRoundedToTwoDecimals() {
        long gloves = add(20.004);
        assertThat(use(gloves, 0.504).ok().number("$.quantity")).isEqualByComparingTo("19.5");
        assertThat(restock(gloves, 1.255).ok().number("$.quantity")).isEqualByComparingTo("20.76");
        assertThat(changes(gloves)).containsExactly("1.26", "-0.50", "20.00");
    }

    @Test
    void eightPeopleCannotShareFiveBoxes() {
        long gloves = add(5);
        var answers = AtTheSameTime.send(nCopies(8, () -> use(gloves, 1)));

        assertThat(answers).filteredOn(a -> a.status() == 200).hasSize(5);
        answers.stream().filter(a -> a.status() != 200).forEach(a -> a.refused(409, "not_enough_stock"));
        assertThat(inStock(gloves)).isEqualByComparingTo("0");
        assertThat(sumOfMovements(gloves)).isEqualByComparingTo("0");
    }

    @Test
    void usingAndRestockingAtTheSameTimeAddUp() {
        long gloves = add(100);
        List<Supplier<Answer>> requests = new ArrayList<>(nCopies(5, () -> use(gloves, 3)));
        requests.addAll(nCopies(5, () -> restock(gloves, 2)));
        AtTheSameTime.send(requests).forEach(Answer::ok);

        assertThat(inStock(gloves)).isEqualByComparingTo("95");
        assertThat(sumOfMovements(gloves)).isEqualByComparingTo("95");
    }

    // ----- low stock -----

    @Test
    void aSupplyIsLowOnlyBelowItsLimit() {
        long gloves = add(6);
        assertThat(use(gloves, 1).ok().<Boolean>at("$.low")).isFalse();
        assertThat(use(gloves, 0.01).ok().<Boolean>at("$.low")).isTrue();
        assertThat(restock(gloves, 0.01).ok().<Boolean>at("$.low")).isFalse();
    }

    @Test
    void theWarningComesOnceWhenTheLimitIsCrossed() {
        Person receptionist = person("sara", Role.RECEPTIONIST);
        long gloves = add(6);
        use(gloves, 1).ok();
        assertThat(lowStockWarnings(dentist)).isEmpty();

        use(gloves, 1.5).ok();
        assertThat(lowStockWarnings(dentist)).containsExactly(Map.of("item", "Gloves", "quantity", "3.5", "unit", "box"));
        assertThat(lowStockWarnings(assistant)).hasSize(1);
        assertThat(lowStockWarnings(receptionist)).isEmpty();

        use(gloves, 1).ok();
        restock(gloves, 1).ok();
        assertThat(lowStockWarnings(dentist)).as("still below the limit").hasSize(1);

        restock(gloves, 10).ok();
        use(gloves, 10).ok();
        assertThat(lowStockWarnings(dentist)).as("crossed a second time").hasSize(2);
    }

    @Test
    void fivePeopleCrossingTheLimitTogetherGiveOneWarning() {
        long gloves = add(7);
        AtTheSameTime.send(nCopies(5, () -> use(gloves, 1))).forEach(Answer::ok);
        assertThat(lowStockWarnings(dentist)).hasSize(1);
    }

    @Test
    void whatIsNotUsedAnyMoreNeverWarns() {
        long gloves = add(6);
        put(assistant, "/api/supplies/" + gloves, details("Gloves", "box", 5, false)).ok();
        assertThat(use(gloves, 6).ok().<Boolean>at("$.low")).isFalse();
        assertThat(lowStockWarnings(dentist)).isEmpty();
    }

    // ----- editing -----

    @Test
    void editingNeverTouchesTheQuantity() {
        long gloves = add(20);
        var body = new HashMap<>(details(" Latex gloves ", " pair ", 25, true));
        body.put("quantity", 999);
        var edited = put(assistant, "/api/supplies/" + gloves, body).ok();

        assertThat(edited.<String>at("$.name")).isEqualTo("Latex gloves");
        assertThat(edited.<String>at("$.unit")).isEqualTo("pair");
        assertThat(edited.number("$.quantity")).isEqualByComparingTo("20");
        assertThat(edited.<Boolean>at("$.low")).isTrue();
        assertThat(changes(gloves)).containsExactly("20.00");
    }

    @Test
    void impossibleValuesAreRefused() {
        long gloves = add(5);
        String one = "/api/supplies/" + gloves;
        List.of(details(" ", "box", 5, true), details("Gloves", " ", 5, true), details("Gloves", "box", -1, true),
                details("G".repeat(121), "box", 5, true), Map.of("name", "Gloves", "unit", "box", "active", true),
                Map.of("name", "Gloves", "unit", "box", "lowStockLimit", 5)).forEach(body -> {
            put(assistant, one, body).refused(400, "validation_failed");
            post(assistant, "/api/supplies", body).refused(400, "validation_failed");
        });
        post(assistant, "/api/supplies", gloves(-1)).refused(400, "validation_failed");
        for (Object wrong : List.of(0, -1, 0.001, "many")) {
            post(assistant, one + "/use", Map.of("quantity", wrong)).refused(400, "validation_failed");
            post(assistant, one + "/restock", Map.of("quantity", wrong)).refused(400, "validation_failed");
        }
        restock(gloves, 1_000_001).refused(400, "validation_failed");
        post(assistant, one + "/use", Map.of("reason", "no quantity")).refused(400, "validation_failed");
        post(assistant, one + "/use", quantity(1, "x".repeat(201))).refused(400, "validation_failed");
        assertThat(get(assistant, "/api/supplies").<List<?>>at("$")).hasSize(1);
        assertThat(inStock(gloves)).isEqualByComparingTo("5");
    }

    @Test
    void anUnknownSupplyIsNotFound() {
        put(assistant, "/api/supplies/99", details("Gloves", "box", 5, true)).refused(404, "not_found");
        use(99, 1).refused(404, "not_found");
        restock(99, 1).refused(404, "not_found");
    }

    // ----- helpers -----

    private static Map<String, Object> details(String name, String unit, Object limit, boolean active) {
        return Map.of("name", name, "unit", unit, "lowStockLimit", limit, "active", active);
    }

    /** With a warning below 5. */
    private static Map<String, Object> gloves(Object quantity) {
        var body = new HashMap<>(details("Gloves", "box", 5, true));
        body.put("quantity", quantity);
        return body;
    }

    private static Map<String, Object> quantity(double quantity) {
        return Map.of("quantity", quantity);
    }

    private static Map<String, Object> quantity(double quantity, String reason) {
        return Map.of("quantity", quantity, "reason", reason);
    }

    private long add(double quantity) {
        return post(assistant, "/api/supplies", gloves(quantity)).ok().id();
    }

    private Answer use(long id, double quantity) {
        return post(assistant, "/api/supplies/" + id + "/use", quantity(quantity));
    }

    private Answer restock(long id, double quantity) {
        return post(assistant, "/api/supplies/" + id + "/restock", quantity(quantity));
    }

    private List<Answer> everyRequest(Person who, long id) {
        String one = "/api/supplies/" + id;
        return List.of(get(who, "/api/supplies"), post(who, "/api/supplies", gloves(1)),
                put(who, one, details("Gloves", "box", 5, true)), post(who, one + "/use", quantity(1)),
                post(who, one + "/restock", quantity(1)), get(who, one + "/movements"));
    }

    private BigDecimal inStock(long id) {
        return jdbc.queryForObject("select quantity from supply where id = ?", BigDecimal.class, id);
    }

    private BigDecimal sumOfMovements(long id) {
        return jdbc.queryForObject("select sum(change) from stock_movement where supply_id = ?", BigDecimal.class, id);
    }

    /** Newest first, with two decimals. */
    private List<String> changes(long id) {
        return get(assistant, "/api/supplies/" + id + "/movements").ok().<List<Number>>at("$[*].change").stream()
                .map(n -> new BigDecimal(n.toString()).setScale(2).toString()).toList();
    }

    private List<Map<String, String>> lowStockWarnings(Person who) {
        waitForMessages();
        return get(who, "/api/notifications").ok().at("$[?(@.type == 'LOW_STOCK')].params");
    }
}
