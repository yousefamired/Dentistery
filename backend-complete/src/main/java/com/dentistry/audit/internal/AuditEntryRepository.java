package com.dentistry.audit.internal;

import com.dentistry.shared.RecordType;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.repository.Repository;

/** Not a JpaRepository, because that one also has delete methods. Entries are only added. */
interface AuditEntryRepository extends Repository<AuditEntry, Long> {

    AuditEntry save(AuditEntry entry);

    List<AuditEntry> findByRecordTypeAndRecordIdOrderByIdDesc(RecordType recordType, long recordId, Limit limit);
}
