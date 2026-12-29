package com.dentistry.inventory.internal;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "instrument_status_change")
class InstrumentChange {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long instrumentId;
    /** Empty for the first one: the day the instrument was added. */
    @Enumerated(EnumType.STRING)
    private InstrumentStatus fromStatus;
    @Enumerated(EnumType.STRING)
    private InstrumentStatus toStatus;
    private Long byUser;
    private Instant at;

    protected InstrumentChange() {} // for JPA

    InstrumentChange(InstrumentStatus fromStatus, Instrument now) {
        this.instrumentId = now.getId();
        this.fromStatus = fromStatus;
        this.toStatus = now.getStatus();
        this.byUser = now.getChangedBy();
        this.at = now.getChangedAt();
    }

    Long getByUser() {
        return byUser;
    }

    InstrumentChangeResponse toResponse(String byName) {
        return new InstrumentChangeResponse(id, toStatus, byName, at);
    }
}
