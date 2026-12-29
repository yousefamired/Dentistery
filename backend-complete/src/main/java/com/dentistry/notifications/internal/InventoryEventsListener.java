package com.dentistry.notifications.internal;

import com.dentistry.identity.Role;
import com.dentistry.inventory.InstrumentBroken;
import com.dentistry.inventory.LowStock;
import java.util.Map;
import java.util.Set;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** Tells the people who work with supplies and instruments. See BookingEventsListener for how listening works. */
@Component
class InventoryEventsListener {

    private static final Set<Role> TREATMENT_ROOM = Set.of(Role.DENTIST, Role.ASSISTANT);

    private final NotificationService notifications;

    InventoryEventsListener(NotificationService notifications) {
        this.notifications = notifications;
    }

    @ApplicationModuleListener
    void on(LowStock event) {
        notifications.tellRoles(TREATMENT_ROOM, NotificationType.LOW_STOCK, Map.of("item", event.item(),
                "quantity", event.quantity().stripTrailingZeros().toPlainString(), "unit", event.unit()));
    }

    @ApplicationModuleListener
    void on(InstrumentBroken event) {
        notifications.tellRoles(TREATMENT_ROOM, NotificationType.INSTRUMENT_BROKEN, Map.of("item", event.item()));
    }
}
