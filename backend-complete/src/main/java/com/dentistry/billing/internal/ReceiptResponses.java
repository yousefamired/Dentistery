package com.dentistry.billing.internal;

import static java.util.stream.Collectors.toMap;

import com.dentistry.catalog.ServiceCatalog;
import com.dentistry.identity.CurrentUserProvider;
import com.dentistry.identity.Permission;
import com.dentistry.identity.UserDirectory;
import com.dentistry.patients.PatientDirectory;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/** Adds the names to receipts, and hides the usual prices from people who may not see them. */
@Component
class ReceiptResponses {

    private final PaymentRepository payments;
    private final PatientDirectory patients;
    private final UserDirectory users;
    private final ServiceCatalog services;
    private final CurrentUserProvider currentUser;

    ReceiptResponses(PaymentRepository payments, PatientDirectory patients, UserDirectory users,
                     ServiceCatalog services, CurrentUserProvider currentUser) {
        this.payments = payments;
        this.patients = patients;
        this.users = users;
        this.services = services;
        this.currentUser = currentUser;
    }

    ReceiptResponse of(Receipt receipt) {
        return of(List.of(receipt)).getFirst();
    }

    List<ReceiptResponse> of(List<Receipt> receipts) {
        return build(receipts, currentUser.current().hasPermission(Permission.FINANCE_VIEW));
    }

    /** With everything in it. Only the admin can read the change history. */
    ReceiptResponse forHistory(Receipt receipt) {
        return build(List.of(receipt), true).getFirst();
    }

    private List<ReceiptResponse> build(List<Receipt> receipts, boolean showUsualPrices) {
        Map<Long, PaymentMethod> method = payments.findByReceiptIdIn(receipts.stream().map(Receipt::getId).toList())
                .stream().collect(toMap(Payment::getReceiptId, Payment::getMethod, (first, later) -> first));
        var patient = patients.byIds(receipts.stream().map(Receipt::getPatientId).toList());
        var allLines = receipts.stream().flatMap(r -> r.getLines().stream()).toList();
        var service = services.byIds(allLines.stream().map(ReceiptLine::getServiceId).toList());
        var name = users.namesOf(Stream.concat(
                receipts.stream().flatMap(r -> Stream.of(r.getDentistId(), r.getIssuedBy())),
                allLines.stream().map(ReceiptLine::getPriceChangedBy)).filter(Objects::nonNull).toList());

        return receipts.stream().map(r -> {
            var lines = r.getLines().stream().map(line -> new ReceiptResponse.Line(line.getId(),
                    service.get(line.getServiceId()).name(), line.getTooth(), line.getPrice(),
                    showUsualPrices ? line.getDefaultPrice() : null,
                    showUsualPrices ? name.get(line.getPriceChangedBy()) : null)).toList();
            ReceiptSums sums = r.sums();
            return new ReceiptResponse(r.getId(), r.getNumber(), r.getBookingId(), r.getPatientId(),
                    patient.get(r.getPatientId()).fullName(), name.get(r.getDentistId()), r.getStatus(), lines,
                    r.getDiscountType(), r.getDiscountValue(), r.getTaxRatePercent(), sums.subtotal(),
                    sums.discountAmount(), sums.taxAmount(), sums.total(), method.get(r.getId()), r.getIssuedBy(),
                    name.get(r.getIssuedBy()), r.getIssuedAt(), r.getCancelReason());
        }).toList();
    }
}
