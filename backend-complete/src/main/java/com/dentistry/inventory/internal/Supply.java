package com.dentistry.inventory.internal;

import com.dentistry.shared.Money;
import com.dentistry.shared.web.ApiException;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/** Something that runs out: gloves, anesthetic, filling material. */
@Entity
@Table(name = "supply")
class Supply {

    /** What a person can edit, for the change history. The quantity has its own list of movements. */
    record Details(String name, String unit, BigDecimal lowStockLimit, boolean active) {}

    private static final BigDecimal MOST = new BigDecimal("1000000000");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;
    private String unit;
    private BigDecimal quantity;
    private BigDecimal lowStockLimit;
    private boolean active;

    protected Supply() {} // for JPA

    Supply(SupplyRequest req) {
        quantity = Money.ZERO;
        change(req);
    }

    final void change(SupplyRequest req) {
        name = req.name().strip();
        unit = req.unit().strip();
        lowStockLimit = Money.round(req.lowStockLimit());
        active = req.active();
    }

    /** @param change negative when something is used */
    void changeStock(BigDecimal change) {
        BigDecimal after = quantity.add(change);
        if (after.signum() < 0) throw ApiException.conflict("not_enough_stock", "There isn't that much in stock");
        if (after.compareTo(MOST) > 0) throw ApiException.invalid("That is too much");
        quantity = after;
    }

    boolean isLow() {
        return active && quantity.compareTo(lowStockLimit) < 0;
    }

    Details toDetails() {
        return new Details(name, unit, lowStockLimit, active);
    }

    SupplyResponse toResponse() {
        return new SupplyResponse(id, name, unit, quantity, lowStockLimit, isLow(), active);
    }

    Long getId() { return id; }
    String getName() { return name; }
    String getUnit() { return unit; }
    BigDecimal getQuantity() { return quantity; }
}
