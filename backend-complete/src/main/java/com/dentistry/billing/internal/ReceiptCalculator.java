package com.dentistry.billing.internal;

import com.dentistry.shared.Money;
import java.math.BigDecimal;
import java.util.List;

/**
 * Subtotal, minus the discount, plus tax on what is left. Plain Java with no database, so it is easy to test:
 * 2,000 minus 10% plus 14% tax is 2,052.
 *
 * <p>Every amount that is printed on the receipt is rounded by itself, so the lines on the paper always add up.
 */
final class ReceiptCalculator {

    private ReceiptCalculator() {}

    static ReceiptSums sums(List<BigDecimal> prices, DiscountType type, BigDecimal discount, BigDecimal taxRatePercent) {
        BigDecimal subtotal = Money.sum(prices.stream());
        BigDecimal discountAmount = switch (type) {
            case NONE -> Money.ZERO;
            case PERCENT -> Money.percentOf(subtotal, discount);
            case AMOUNT -> Money.round(discount);
        };
        BigDecimal afterDiscount = subtotal.subtract(discountAmount);
        BigDecimal taxAmount = Money.percentOf(afterDiscount, taxRatePercent);
        return new ReceiptSums(subtotal, discountAmount, taxAmount, afterDiscount.add(taxAmount));
    }
}
