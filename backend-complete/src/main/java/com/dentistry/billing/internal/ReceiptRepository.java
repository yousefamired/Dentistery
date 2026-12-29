package com.dentistry.billing.internal;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface ReceiptRepository extends JpaRepository<Receipt, Long> {

    @Query("select r.bookingId from Receipt r where r.id = :id")
    Optional<Long> findBookingId(long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Receipt r where r.id = :id")
    Optional<Receipt> findForUpdate(long id);

    /** The one receipt of a visit that counts: a draft or a paid one. */
    Optional<Receipt> findByBookingIdAndStatusNot(long bookingId, ReceiptStatus status);

    List<Receipt> findByBookingIdInAndStatus(Collection<Long> bookingIds, ReceiptStatus status);

    List<Receipt> findByPatientIdAndStatusNotOrderByIdDesc(long patientId, ReceiptStatus status);

    /** Issued from a moment up to, but not including, another one. Also the ones that were cancelled later. */
    @Query("select r from Receipt r where r.issuedAt >= :from and r.issuedAt < :until order by r.issuedAt desc, r.id desc")
    List<Receipt> findIssued(Instant from, Instant until);
}
