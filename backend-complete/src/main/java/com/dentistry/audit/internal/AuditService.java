package com.dentistry.audit.internal;

import com.dentistry.identity.UserDirectory;
import com.dentistry.settings.ClinicClock;
import com.dentistry.shared.RecordChanged;
import com.dentistry.shared.RecordType;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
class AuditService {

    private final AuditEntryRepository entries;
    private final UserDirectory users;
    private final ClinicClock clock;
    private final JsonMapper json;

    AuditService(AuditEntryRepository entries, UserDirectory users, ClinicClock clock, JsonMapper json) {
        this.entries = entries;
        this.users = users;
        this.clock = clock;
        this.json = json;
    }

    /** MANDATORY: part of the transaction that makes the change. Both are saved, or neither. */
    @Transactional(propagation = Propagation.MANDATORY)
    void keep(RecordChanged change) {
        var differences = Differences.between(change.before(), change.after(), json);
        if (differences.isNothing()) return;
        entries.save(new AuditEntry(change.type(), change.recordId(), change.changedBy(), clock.instant(),
                withAbout(differences.before(), change), withAbout(differences.after(), change)));
    }

    /** Newest first. */
    @Transactional(readOnly = true)
    List<AuditEntryResponse> ofRecord(RecordType type, long recordId) {
        var found = entries.findByRecordTypeAndRecordIdOrderByIdDesc(type, recordId, Limit.of(200));
        var name = users.namesOf(found.stream().map(AuditEntry::getChangedBy).toList());
        return found.stream().map(e -> e.toResponse(name.get(e.getChangedBy()))).toList();
    }

    /** Says which one it was, such as the month of a salary, even when that didn't change. */
    private Map<String, Object> withAbout(Map<String, Object> values, RecordChanged change) {
        if (values == null) return null;
        var all = new HashMap<String, Object>();
        change.about().forEach((name, value) -> all.put(name, json.convertValue(value, Object.class)));
        all.putAll(values);
        return all;
    }
}
