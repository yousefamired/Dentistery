package com.dentistry.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.dentistry.shared.web.ApiException;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class DateSpanTest {

    static final LocalDate MONDAY = LocalDate.of(2027, 1, 4);

    @Test
    void bothEndsAreIncluded() {
        assertThat(DateSpan.of(MONDAY, MONDAY, 7).days()).containsExactly(MONDAY);
        assertThat(DateSpan.of(MONDAY, MONDAY.plusDays(2), 7).days())
                .containsExactly(MONDAY, MONDAY.plusDays(1), MONDAY.plusDays(2));
    }

    @Test
    void theLongestSpanIsAllowedAndOneDayMoreIsNot() {
        assertThat(DateSpan.of(MONDAY, MONDAY.plusDays(6), 7).days()).hasSize(7);
        assertThatThrownBy(() -> DateSpan.of(MONDAY, MONDAY.plusDays(7), 7)).isInstanceOf(ApiException.class);
    }

    @Test
    void theEndIsNotBeforeTheStart() {
        assertThatThrownBy(() -> DateSpan.of(MONDAY, MONDAY.minusDays(1), 7)).isInstanceOf(ApiException.class);
    }
}
