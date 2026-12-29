package com.dentistry.billing.internal;

import static com.dentistry.billing.internal.DiscountType.AMOUNT;
import static com.dentistry.billing.internal.DiscountType.NONE;
import static com.dentistry.billing.internal.DiscountType.PERCENT;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReceiptCalculatorTest {

    private static ReceiptSums sums(List<String> prices, DiscountType type, String discount, String taxRate) {
        return ReceiptCalculator.sums(prices.stream().map(BigDecimal::new).toList(), type,
                new BigDecimal(discount), new BigDecimal(taxRate));
    }

    /** Compares the text, so 750 instead of 750.00 is a mistake too. */
    private static void assertSums(ReceiptSums sums, String subtotal, String discount, String tax, String total) {
        assertThat(Arrays.asList(sums.subtotal(), sums.discountAmount(), sums.taxAmount(), sums.total()))
                .extracting(BigDecimal::toPlainString).containsExactly(subtotal, discount, tax, total);
    }

    @Test
    void discountFirstThenTaxOnWhatIsLeft() {
        assertSums(sums(List.of("1500", "500"), PERCENT, "10", "14"), "2000.00", "200.00", "252.00", "2052.00");
    }

    @Test
    void aFixedDiscountAndNoTax() {
        assertSums(sums(List.of("800"), AMOUNT, "50", "0"), "800.00", "50.00", "0.00", "750.00");
    }

    @Test
    void withoutADiscountItsValueDoesNotCount() {
        assertSums(sums(List.of("800"), NONE, "50", "14"), "800.00", "0.00", "112.00", "912.00");
    }

    @Test
    void nothingIsLeftToTaxAfterAFullDiscount() {
        assertSums(sums(List.of("1500", "500"), PERCENT, "100", "14"), "2000.00", "2000.00", "0.00", "0.00");
        assertSums(sums(List.of("1500", "500"), AMOUNT, "2000", "14"), "2000.00", "2000.00", "0.00", "0.00");
    }

    @Test
    void halfACentIsRoundedUp() {
        assertSums(sums(List.of("0.05"), PERCENT, "10", "0"), "0.05", "0.01", "0.00", "0.04");
        assertSums(sums(List.of("100.10"), NONE, "0", "5"), "100.10", "0.00", "5.01", "105.11"); // 5.005
        assertSums(sums(List.of("100.08"), NONE, "0", "5"), "100.08", "0.00", "5.00", "105.08"); // 5.004
    }

    @Test
    void everyAmountIsRoundedByItselfSoTheReceiptAddsUp() {
        // The discount is 11.108889 and the tax 3.1108.
        assertSums(sums(List.of("33.33"), PERCENT, "33.33", "14"), "33.33", "11.11", "3.11", "25.33");
    }

    /** In double, 0.1 + 0.2 is 0.30000000000000004. */
    @Test
    void manySmallPricesAddUpExactly() {
        assertSums(sums(Collections.nCopies(1000, "0.10"), NONE, "0", "0"), "100.00", "0.00", "0.00", "100.00");
    }
}
