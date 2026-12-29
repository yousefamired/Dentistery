package com.dentistry.inventory.internal;

import com.dentistry.identity.CurrentUserProvider;
import com.dentistry.identity.UserDirectory;
import com.dentistry.inventory.InstrumentBroken;
import com.dentistry.settings.ClinicClock;
import com.dentistry.shared.web.ApiException;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class InstrumentService {

    private final InstrumentRepository instruments;
    private final InstrumentChangeRepository changes;
    private final UserDirectory users;
    private final CurrentUserProvider currentUser;
    private final ClinicClock clock;
    private final ApplicationEventPublisher events;

    InstrumentService(InstrumentRepository instruments, InstrumentChangeRepository changes, UserDirectory users,
                      CurrentUserProvider currentUser, ClinicClock clock, ApplicationEventPublisher events) {
        this.instruments = instruments;
        this.changes = changes;
        this.users = users;
        this.currentUser = currentUser;
        this.clock = clock;
        this.events = events;
    }

    @Transactional(readOnly = true)
    List<InstrumentResponse> list() {
        var all = instruments.findAll(Sort.by("id"));
        var name = users.namesOf(all.stream().map(Instrument::getChangedBy).toList());
        return all.stream().map(i -> i.toResponse(name.get(i.getChangedBy()))).toList();
    }

    @Transactional
    InstrumentResponse add(String name) {
        Instrument added = instruments.save(new Instrument(name, currentUser.current().id(), clock.instant()));
        changes.save(new InstrumentChange(null, added));
        return response(added);
    }

    @Transactional
    InstrumentResponse changeStatus(long id, InstrumentStatus next) {
        Instrument instrument = instruments.findForUpdate(id).orElseThrow(() -> ApiException.notFound("Instrument"));
        InstrumentStatus before = instrument.getStatus();
        instrument.become(next, currentUser.current().id(), clock.instant());
        changes.save(new InstrumentChange(before, instrument));
        if (next == InstrumentStatus.BROKEN) events.publishEvent(new InstrumentBroken(instrument.getName()));
        return response(instrument);
    }

    /** Newest first. */
    @Transactional(readOnly = true)
    List<InstrumentChangeResponse> changesOf(long id) {
        var found = changes.findByInstrumentIdOrderByIdDesc(id);
        var name = users.namesOf(found.stream().map(InstrumentChange::getByUser).toList());
        return found.stream().map(c -> c.toResponse(name.get(c.getByUser()))).toList();
    }

    private InstrumentResponse response(Instrument instrument) {
        return instrument.toResponse(users.get(instrument.getChangedBy()).fullName());
    }
}
