package com.dentistry.inventory.internal;

import java.util.Set;

/** The allowed moves are those of docs/architecture/05-states.md. */
enum InstrumentStatus {
    AVAILABLE, IN_STERILIZATION, BROKEN, RETIRED;

    boolean canBecome(InstrumentStatus next) {
        Set<InstrumentStatus> allowed = switch (this) {
            case AVAILABLE -> Set.of(IN_STERILIZATION, BROKEN, RETIRED);
            case IN_STERILIZATION -> Set.of(AVAILABLE, BROKEN);
            case BROKEN -> Set.of(AVAILABLE, RETIRED);
            case RETIRED -> Set.of(); // never comes back
        };
        return allowed.contains(next);
    }
}
