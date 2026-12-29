package com.dentistry.inventory.internal;

import com.dentistry.shared.IllegalMoveException;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** One tool or device, followed on its own. */
@Entity
@Table(name = "instrument")
class Instrument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;
    @Enumerated(EnumType.STRING)
    private InstrumentStatus status = InstrumentStatus.AVAILABLE;
    private Long changedBy;
    private Instant changedAt;

    protected Instrument() {} // for JPA

    Instrument(String name, long changedBy, Instant changedAt) {
        this.name = name.strip();
        this.changedBy = changedBy;
        this.changedAt = changedAt;
    }

    void become(InstrumentStatus next, long userId, Instant now) {
        if (!status.canBecome(next)) throw new IllegalMoveException(status, "become " + next);
        status = next;
        changedBy = userId;
        changedAt = now;
    }

    InstrumentResponse toResponse(String changedByName) {
        return new InstrumentResponse(id, name, status, changedByName, changedAt);
    }

    Long getId() { return id; }
    String getName() { return name; }
    InstrumentStatus getStatus() { return status; }
    Long getChangedBy() { return changedBy; }
    Instant getChangedAt() { return changedAt; }
}
