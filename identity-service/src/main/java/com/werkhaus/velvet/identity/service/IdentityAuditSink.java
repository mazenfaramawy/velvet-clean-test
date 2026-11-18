package com.werkhaus.velvet.identity.service;

import com.werkhaus.velvet.common.audit.AuditEvent;
import com.werkhaus.velvet.common.audit.AuditSink;
import com.werkhaus.velvet.common.web.CorrelationId;
import com.werkhaus.velvet.identity.domain.AuditLogEntry;
import com.werkhaus.velvet.identity.repository.AuditLogRepository;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;

/** Persists audit events to identity's own {@code audit_log}, inside the caller's transaction. */
@Component
public class IdentityAuditSink implements AuditSink {

    private final AuditLogRepository repository;

    public IdentityAuditSink(AuditLogRepository repository) {
        this.repository = repository;
    }

    @Override
    public void record(AuditEvent event) {
        repository.save(AuditLogEntry.from(event, MDC.get(CorrelationId.MDC_KEY)));
    }
}
