package com.dentistry.inventory.internal;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface InstrumentChangeRepository extends JpaRepository<InstrumentChange, Long> {

    List<InstrumentChange> findByInstrumentIdOrderByIdDesc(long instrumentId);
}
