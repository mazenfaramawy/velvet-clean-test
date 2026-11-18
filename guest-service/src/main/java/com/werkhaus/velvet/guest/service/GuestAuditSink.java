package com.werkhaus.velvet.guest.service;

import com.werkhaus.velvet.common.audit.AuditEvent;
import com.werkhaus.velvet.common.audit.AuditSink;
import com.werkhaus.velvet.common.web.CorrelationId;
import com.werkhaus.velvet.guest.domain.AuditLogEntry;
import com.werkhaus.velvet.guest.repository.AuditLogRepository;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;

@Component
public class GuestAuditSink implements AuditSink {

    private final AuditLogRepository repository;

    public GuestAuditSink(AuditLogRepository repository) {
        this.repository = repository;
    }

    @Override
    public void record(AuditEvent event) {
        repository.save(AuditLogEntry.from(event, MDC.get(CorrelationId.MDC_KEY)));
    }
}
