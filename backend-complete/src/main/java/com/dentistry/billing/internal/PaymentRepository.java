package com.dentistry.billing.internal;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface PaymentRepository extends JpaRepository<Payment, Long> {

    List<Payment> findByReceiptIdIn(Collection<Long> receiptIds);

    @Query("""
            select p from Payment p where p.receivedBy = :userId and p.receivedAt >= :from and p.receivedAt < :until
            order by p.receivedAt, p.id""")
    List<Payment> findReceived(long userId, Instant from, Instant until);
}
