package com.dentistry.audit.internal;

import com.dentistry.shared.RecordChanged;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Hears changes from every module. A plain {@code @EventListener} runs at once, inside the change itself. That is the
 * opposite of a notification, and on purpose: a change without its history entry must not happen.
 */
@Component
class RecordChangeListener {

    private final AuditService audit;

    RecordChangeListener(AuditService audit) {
        this.audit = audit;
    }

    @EventListener
    void on(RecordChanged change) {
        audit.keep(change);
    }
}
