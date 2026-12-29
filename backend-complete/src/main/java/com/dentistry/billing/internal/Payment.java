package com.dentistry.billing.internal;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Money that was received. Kept apart from the receipt (what is owed), so paying in parts can be added later without
 * changing what is there: a receipt would simply have more than one payment.
 */
@Entity
@Table(name = "payment")
class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long receiptId;
    private BigDecimal amount;
    @Enumerated(EnumType.STRING)
    private PaymentMethod method;
    private Long receivedBy;
    private Instant receivedAt;

    protected Payment() {} // for JPA

    Payment(long receiptId, BigDecimal amount, PaymentMethod method, long receivedBy, Instant receivedAt) {
        this.receiptId = receiptId;
        this.amount = amount;
        this.method = method;
        this.receivedBy = receivedBy;
        this.receivedAt = receivedAt;
    }

    Long getReceiptId() { return receiptId; }
    BigDecimal getAmount() { return amount; }
    PaymentMethod getMethod() { return method; }
    Instant getReceivedAt() { return receivedAt; }
}
