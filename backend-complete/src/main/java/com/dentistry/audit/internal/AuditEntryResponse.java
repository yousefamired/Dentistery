package com.dentistry.audit.internal;

import java.time.Instant;
import java.util.Map;

record AuditEntryResponse(long id, String changedByName, Instant changedAt, Map<String, Object> before,
                          Map<String, Object> after) {}
