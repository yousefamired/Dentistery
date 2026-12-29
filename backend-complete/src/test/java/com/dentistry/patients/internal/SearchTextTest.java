package com.dentistry.patients.internal;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SearchTextTest {

    @ParameterizedTest
    @CsvSource({
            "أحمد, احمد", "إيمان, ايمان", "آدم, ادم", "ٱحمد, احمد", // the forms of alef
            "فاطمة, فاطمه", "منى, مني", "رؤوف, رووف", "هانئ, هاني",
            "مُحَمَّد, محمد", "مـحـمـد, محمد", // vowel marks and stretching lines
            "José, jose", "MONA, mona"})
    void spellingsOfOneNameBecomeTheSame(String typed, String other) {
        assertThat(SearchText.name(typed)).isEqualTo(SearchText.name(other)).isEqualTo(other);
    }

    @Test
    void differentNamesStayDifferent() {
        assertThat(SearchText.name("سمير")).isNotEqualTo(SearchText.name("سمر"));
    }

    @Test
    void extraSpacesDoNotCount() {
        assertThat(SearchText.name("  Omar   Ali ")).isEqualTo("omar ali");
    }

    @ParameterizedTest
    @CsvSource({"0100 555 1234", "0100-555-1234", "+20 100 555 1234", "+20 0100 555 1234", "0020 100 555 1234",
            "٠١٠٠ ٥٥٥ ١٢٣٤", "+٢٠ ١٠٠ ٥٥٥ ١٢٣٤"})
    void anEgyptianNumberBecomesWhatPeopleDial(String typed) {
        assertThat(SearchText.phone(typed)).isEqualTo("01005551234");
    }

    @Test
    void aNumberFromAnotherCountryKeepsItsCode() {
        assertThat(SearchText.phone("+971 50 123 4567")).isEqualTo("971501234567");
    }

    @Test
    void textWithoutDigitsHasNoPhone() {
        assertThat(SearchText.phone("unknown")).isEmpty();
    }
}
