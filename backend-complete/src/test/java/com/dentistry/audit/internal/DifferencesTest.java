package com.dentistry.audit.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class DifferencesTest {

    record Line(String name, BigDecimal price) {}

    record Bill(long id, String title, BigDecimal total, String note, List<Line> lines) {}

    static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    void onlyChangedValuesAreKept() {
        var difference = between(bill("Rent", "10", null, "5"), bill("Rent", "12", "late", "5"));
        assertThat(difference.before()).containsOnlyKeys("total", "note").containsEntry("note", null);
        assertThat(difference.after()).containsOnlyKeys("total", "note").containsEntry("note", "late");
        assertThat(difference.isNothing()).isFalse();
    }

    @Test
    void zerosAtTheEndAreNoDifference() {
        assertThat(between(bill("Rent", "10", null, "5"), bill("Rent", "10.00", null, "5")).isNothing()).isTrue();
        assertThat(between(bill("Rent", "0", null, "5"), bill("Rent", "0.00", null, "5")).isNothing()).isTrue();
    }

    @Test
    void aChangeInsideAListCounts() {
        var difference = between(bill("Rent", "10", null, "5"), bill("Rent", "10", null, "6"));
        assertThat(difference.after()).containsOnlyKeys("lines");
    }

    @Test
    void aNewOrRemovedRecordKeepsEverythingButItsId() {
        var bill = bill("Rent", "10", null, "5");
        assertThat(between(null, bill).before()).isNull();
        assertThat(between(null, bill).after()).containsOnlyKeys("title", "total", "note", "lines");
        assertThat(between(null, bill).isNothing()).isFalse();
        assertThat(between(bill, null).before()).containsOnlyKeys("title", "total", "note", "lines");
        assertThat(between(bill, null).after()).isNull();
        assertThat(between(bill, null).isNothing()).isFalse();
    }

    /** The answer of a request leaves out what somebody may not see. */
    @Test
    void aValueThatIsOnlyOnOneSideCounts() {
        var difference = between(Map.of("a", 1), Map.of("a", 1, "b", 2));
        assertThat(difference.before()).isEmpty();
        assertThat(difference.after()).containsOnlyKeys("b");
        assertThat(difference.isNothing()).isFalse();
    }

    private static Bill bill(String title, String total, String note, String price) {
        return new Bill(1, title, new BigDecimal(total), note, List.of(new Line("Lamp", new BigDecimal(price))));
    }

    private static Differences between(Object before, Object after) {
        return Differences.between(before, after, JSON);
    }
}
