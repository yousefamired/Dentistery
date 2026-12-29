package com.dentistry.inventory.internal;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

/** One change of a quantity. All movements of a supply together add up to what is in stock. */
@Entity
@Table(name = "stock_movement")
class StockMovement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long supplyId;
    private BigDecimal change;
    private String reason;
    private Long byUser;
    private Instant at;

    protected StockMovement() {} // for JPA

    StockMovement(long supplyId, BigDecimal change, String reason, long byUser, Instant at) {
        this.supplyId = supplyId;
        this.change = change;
        this.reason = reason;
        this.byUser = byUser;
        this.at = at;
    }

    Long getByUser() {
        return byUser;
    }

    MovementResponse toResponse(String byName) {
        return new MovementResponse(id, change, reason, byName, at);
    }
}
