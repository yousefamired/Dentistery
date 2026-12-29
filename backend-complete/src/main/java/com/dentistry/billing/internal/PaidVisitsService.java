package com.dentistry.billing.internal;

import static java.util.stream.Collectors.toMap;

import com.dentistry.treatments.PaidReceipt;
import com.dentistry.treatments.PaidVisits;
import java.util.Collection;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Answers the question of the treatments module. See {@link PaidVisits} for why it is asked this way round. */
@Service
class PaidVisitsService implements PaidVisits {

    private final ReceiptRepository receipts;

    PaidVisitsService(ReceiptRepository receipts) {
        this.receipts = receipts;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, PaidReceipt> paidReceipts(Collection<Long> bookingIds) {
        return receipts.findByBookingIdInAndStatus(bookingIds, ReceiptStatus.PAID).stream()
                .collect(toMap(Receipt::getBookingId, r -> new PaidReceipt(r.getId(), r.getNumber())));
    }
}
