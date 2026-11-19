package com.werkhaus.velvet.reservation.service;

import com.werkhaus.velvet.common.audit.AuditEvent;
import com.werkhaus.velvet.common.audit.AuditSink;
import com.werkhaus.velvet.common.web.CorrelationId;
import com.werkhaus.velvet.reservation.domain.ReservationAuditEntry;
import com.werkhaus.velvet.reservation.repository.ReservationAuditRepository;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;

/** Persists the @Audited status changes to reservation_audit, in the same transaction as the change. */
@Component
public class ReservationAuditSink implements AuditSink {

    private final ReservationAuditRepository repository;

    public ReservationAuditSink(ReservationAuditRepository repository) {
        this.repository = repository;
    }

    @Override
    public void record(AuditEvent event) {
        repository.save(ReservationAuditEntry.from(event, MDC.get(CorrelationId.MDC_KEY)));
    }
}
