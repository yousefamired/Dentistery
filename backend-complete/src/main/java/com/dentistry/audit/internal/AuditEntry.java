package com.dentistry.audit.internal;

import com.dentistry.shared.RecordType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Map;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** One change of one record. Immutable here, and a trigger in the database refuses to change or delete a row. */
@Entity
@Immutable
@Table(name = "audit_entry")
class AuditEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    private RecordType recordType;
    private Long recordId;
    private Long changedBy;
    private Instant changedAt;
    /** Only the values that changed. Empty = the record was new. */
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> before;
    /** Empty = the record was removed. */
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> after;

    protected AuditEntry() {} // for JPA

    AuditEntry(RecordType recordType, long recordId, long changedBy, Instant changedAt, Map<String, Object> before,
               Map<String, Object> after) {
        this.recordType = recordType;
        this.recordId = recordId;
        this.changedBy = changedBy;
        this.changedAt = changedAt;
        this.before = before;
        this.after = after;
    }

    Long getChangedBy() {
        return changedBy;
    }

    AuditEntryResponse toResponse(String changedByName) {
        return new AuditEntryResponse(id, changedByName, changedAt, before, after);
    }
}
