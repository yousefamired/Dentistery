package com.dentistry.billing.internal;

import com.dentistry.treatments.TreatmentInfo;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.Objects;

/** One treatment on a receipt. Its usual price is copied, so a new price list never changes an old receipt. */
@Entity
@Table(name = "receipt_line")
class ReceiptLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "receipt_id")
    private Receipt receipt;

    private Long treatmentId;
    @Column(name = "catalog_item_id")
    private Long serviceId;
    private String tooth;
    private BigDecimal defaultPrice;
    private BigDecimal price;
    /** Who asked for another price than usual. Empty = the usual price. */
    private Long priceChangedBy;

    protected ReceiptLine() {} // for JPA

    ReceiptLine(Receipt receipt, TreatmentInfo treatment, BigDecimal defaultPrice) {
        this.receipt = receipt;
        this.treatmentId = treatment.id();
        this.serviceId = treatment.serviceId();
        this.tooth = treatment.tooth();
        this.defaultPrice = defaultPrice;
        this.price = defaultPrice;
    }

    void changePrice(BigDecimal newPrice, long userId) {
        if (newPrice.compareTo(price) == 0) return;
        price = newPrice;
        priceChangedBy = newPrice.compareTo(defaultPrice) == 0 ? null : userId;
    }

    void followTooth(TreatmentInfo treatment) {
        tooth = treatment.tooth();
    }

    /** Still the same work, so a price that somebody changed stays. */
    boolean isFor(TreatmentInfo t) {
        return treatmentId == t.id() && serviceId == t.serviceId();
    }

    boolean showsExactly(TreatmentInfo t) {
        return isFor(t) && Objects.equals(tooth, t.tooth());
    }

    Long getId() { return id; }
    Long getTreatmentId() { return treatmentId; }
    Long getServiceId() { return serviceId; }
    String getTooth() { return tooth; }
    BigDecimal getDefaultPrice() { return defaultPrice; }
    BigDecimal getPrice() { return price; }
    Long getPriceChangedBy() { return priceChangedBy; }
}
