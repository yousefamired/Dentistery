package com.dentistry.treatments.internal;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface TreatmentRepository extends JpaRepository<Treatment, Long> {

    List<Treatment> findByBookingIdInOrderById(Collection<Long> bookingIds);

    @Query("select t.bookingId from Treatment t where t.id = :id")
    Optional<Long> findBookingId(long id);
}
