package com.dentistry.audit.internal;

import com.dentistry.identity.Access;
import com.dentistry.shared.RecordType;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Only the admin, because it contains salaries and prices. */
@RestController
class AuditController {

    private final AuditService service;

    AuditController(AuditService service) {
        this.service = service;
    }

    @GetMapping("/api/audit")
    @PreAuthorize(Access.ADMIN)
    List<AuditEntryResponse> ofRecord(@RequestParam RecordType type, @RequestParam long recordId) {
        return service.ofRecord(type, recordId);
    }
}
