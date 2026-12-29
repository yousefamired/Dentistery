package com.dentistry.billing.internal;

import com.dentistry.scheduling.VisitInfo;
import com.dentistry.shared.Money;
import com.dentistry.shared.web.ApiException;
import com.dentistry.treatments.TreatmentInfo;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.hibernate.annotations.BatchSize;

/**
 * What a patient owes for one visit. It starts as a draft, which may still change. Once it is paid it is a document:
 * it can only be cancelled, never changed or deleted.
 */
@Entity
@Table(name = "receipt")
class Receipt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Such as 00042. A draft has none, so a draft that nobody finishes leaves no gap. */
    private String number;

    private Long bookingId;
    private Long patientId;
    @Column(name = "dentist_user_id")
    private Long dentistId;

    @Enumerated(EnumType.STRING)
    private ReceiptStatus status = ReceiptStatus.DRAFT;

    @OneToMany(mappedBy = "receipt", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("treatmentId")
    @BatchSize(size = 100)
    private List<ReceiptLine> lines = new ArrayList<>();

    @Enumerated(EnumType.STRING)
    private DiscountType discountType = DiscountType.NONE;
    private BigDecimal discountValue = Money.ZERO;
    private BigDecimal taxRatePercent = Money.ZERO;
    private BigDecimal total = Money.ZERO;

    private Long issuedBy;
    private Instant issuedAt;
    private String cancelReason;
    private Instant createdAt;

    protected Receipt() {} // for JPA

    Receipt(VisitInfo visit, Instant createdAt) {
        this.bookingId = visit.bookingId();
        this.patientId = visit.patientId();
        this.dentistId = visit.dentistId();
        this.createdAt = createdAt;
    }

    /** Makes the lines fit what is recorded in the visit now, but keeps prices that somebody already changed. */
    void follow(List<TreatmentInfo> treatments, Function<TreatmentInfo, BigDecimal> usualPrice) {
        requireDraft();
        lines.removeIf(line -> treatments.stream().noneMatch(line::isFor));
        for (TreatmentInfo t : treatments) {
            lines.stream().filter(line -> line.isFor(t)).findFirst().ifPresentOrElse(
                    line -> line.followTooth(t),
                    () -> lines.add(new ReceiptLine(this, t, usualPrice.apply(t))));
        }
        lines.sort(Comparator.comparing(ReceiptLine::getTreatmentId));
        if (discountType == DiscountType.AMOUNT) discountValue = discountValue.min(sums().subtotal());
        total = sums().total();
    }

    /** @param prices the new price of every line, by line id */
    void edit(Map<Long, BigDecimal> prices, DiscountType type, BigDecimal discount, BigDecimal taxRate, long userId) {
        requireDraft();
        lines.forEach(line -> line.changePrice(Money.round(prices.get(line.getId())), userId));
        BigDecimal most = switch (type) {
            case NONE -> null;
            case PERCENT -> Money.HUNDRED;
            case AMOUNT -> Money.sum(lines.stream().map(ReceiptLine::getPrice));
        };
        if (most != null && (discount.signum() < 0 || discount.compareTo(most) > 0)) {
            throw ApiException.badRequest("invalid_discount", "The discount is larger than the amount");
        }
        discountType = type;
        discountValue = type == DiscountType.NONE ? Money.ZERO : Money.round(discount);
        taxRatePercent = Money.round(taxRate);
        total = sums().total();
    }

    boolean showsExactly(List<TreatmentInfo> treatments) {
        return lines.size() == treatments.size()
                && treatments.stream().allMatch(t -> lines.stream().anyMatch(line -> line.showsExactly(t)));
    }

    void issue(String number, long userId, Instant now) {
        requireDraft();
        this.number = number;
        issuedBy = userId;
        issuedAt = now;
        status = ReceiptStatus.PAID;
    }

    void cancel(String reason) {
        requirePaid();
        cancelReason = reason.strip();
        status = ReceiptStatus.CANCELLED;
    }

    void requireDraft() {
        if (status != ReceiptStatus.DRAFT) throw locked();
    }

    void requirePaid() {
        if (status != ReceiptStatus.PAID) throw locked();
    }

    private static ApiException locked() {
        return ApiException.conflict("receipt_locked", "This receipt can't be changed");
    }

    ReceiptSums sums() {
        return ReceiptCalculator.sums(lines.stream().map(ReceiptLine::getPrice).toList(),
                discountType, discountValue, taxRatePercent);
    }

    Long getId() { return id; }
    String getNumber() { return number; }
    Long getBookingId() { return bookingId; }
    Long getPatientId() { return patientId; }
    Long getDentistId() { return dentistId; }
    ReceiptStatus getStatus() { return status; }
    List<ReceiptLine> getLines() { return List.copyOf(lines); }
    DiscountType getDiscountType() { return discountType; }
    BigDecimal getDiscountValue() { return discountValue; }
    BigDecimal getTaxRatePercent() { return taxRatePercent; }
    BigDecimal getTotal() { return total; }
    Long getIssuedBy() { return issuedBy; }
    Instant getIssuedAt() { return issuedAt; }
    String getCancelReason() { return cancelReason; }
}
