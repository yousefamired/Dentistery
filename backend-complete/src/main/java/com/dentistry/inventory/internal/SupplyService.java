package com.dentistry.inventory.internal;

import com.dentistry.identity.CurrentUserProvider;
import com.dentistry.identity.UserDirectory;
import com.dentistry.inventory.LowStock;
import com.dentistry.settings.ClinicClock;
import com.dentistry.shared.Money;
import com.dentistry.shared.RecordChanged;
import com.dentistry.shared.RecordType;
import com.dentistry.shared.web.ApiException;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class SupplyService {

    private final SupplyRepository supplies;
    private final StockMovementRepository movements;
    private final UserDirectory users;
    private final CurrentUserProvider currentUser;
    private final ClinicClock clock;
    private final ApplicationEventPublisher events;

    SupplyService(SupplyRepository supplies, StockMovementRepository movements, UserDirectory users,
                  CurrentUserProvider currentUser, ClinicClock clock, ApplicationEventPublisher events) {
        this.supplies = supplies;
        this.movements = movements;
        this.users = users;
        this.currentUser = currentUser;
        this.clock = clock;
        this.events = events;
    }

    @Transactional(readOnly = true)
    List<SupplyResponse> list() {
        return supplies.findAll(Sort.by("id")).stream().map(Supply::toResponse).toList();
    }

    @Transactional
    SupplyResponse add(SupplyRequest req) {
        Supply supply = supplies.save(new Supply(req));
        BigDecimal first = req.quantity() == null ? Money.ZERO : Money.round(req.quantity());
        if (first.signum() > 0) move(supply, first, "");
        return supply.toResponse();
    }

    @Transactional
    SupplyResponse update(long id, SupplyRequest req) {
        Supply supply = load(id);
        var before = supply.toDetails();
        supply.change(req);
        events.publishEvent(new RecordChanged(RecordType.SUPPLY, id, currentUser.current().id(), before,
                supply.toDetails()));
        return supply.toResponse();
    }

    /** Warns when the limit is crossed, not on every use after that. */
    @Transactional
    SupplyResponse use(long id, QuantityRequest req) {
        Supply supply = load(id);
        boolean wasLow = supply.isLow();
        move(supply, Money.round(req.quantity()).negate(), req.reason());
        if (!wasLow && supply.isLow()) {
            events.publishEvent(new LowStock(supply.getName(), supply.getQuantity(), supply.getUnit()));
        }
        return supply.toResponse();
    }

    @Transactional
    SupplyResponse restock(long id, QuantityRequest req) {
        Supply supply = load(id);
        move(supply, Money.round(req.quantity()), req.reason());
        return supply.toResponse();
    }

    /** Newest first. */
    @Transactional(readOnly = true)
    List<MovementResponse> movements(long id) {
        var found = movements.findBySupplyIdOrderByIdDesc(id, Limit.of(500));
        var name = users.namesOf(found.stream().map(StockMovement::getByUser).toList());
        return found.stream().map(m -> m.toResponse(name.get(m.getByUser()))).toList();
    }

    private void move(Supply supply, BigDecimal change, String reason) {
        supply.changeStock(change);
        movements.save(new StockMovement(supply.getId(), change, reason == null ? "" : reason.strip(),
                currentUser.current().id(), clock.instant()));
    }

    private Supply load(long id) {
        return supplies.findForUpdate(id).orElseThrow(() -> ApiException.notFound("Supply"));
    }
}
