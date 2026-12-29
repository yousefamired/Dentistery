package com.dentistry.treatments.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.dentistry.shared.web.ApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ToothTest {

    @Test
    void adultsHaveFourQuartersOfEightTeeth() {
        everyToothIsGood(1, 4, 8);
    }

    @Test
    void childrenHaveFourQuartersOfFiveTeeth() {
        everyToothIsGood(5, 8, 5);
    }

    @Test
    void workThatIsNotAboutOneToothHasNoNumber() {
        assertThatCode(() -> Tooth.check(null)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"19", "49", "10", "40", "56", "86", "50", "09", "91", "3", "361", " 36", "36 ", "3a", "٣٦", "-1"})
    void anythingElseIsRefused(String number) {
        assertThatThrownBy(() -> Tooth.check(number)).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.getCode()).isEqualTo("invalid_tooth"));
    }

    private static void everyToothIsGood(int firstQuarter, int lastQuarter, int teeth) {
        for (int quarter = firstQuarter; quarter <= lastQuarter; quarter++) {
            for (int tooth = 1; tooth <= teeth; tooth++) {
                String number = "" + quarter + tooth;
                assertThatCode(() -> Tooth.check(number)).as(number).doesNotThrowAnyException();
            }
        }
    }
}
