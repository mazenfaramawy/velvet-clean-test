package com.werkhaus.velvet.common.audit.service;

import com.werkhaus.velvet.common.audit.Audited;
import com.werkhaus.velvet.common.audit.AuditableOutcome;
import com.werkhaus.velvet.common.audit.LogExecutionTime;
import com.werkhaus.velvet.common.error.BusinessRuleException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.common.audit.AuditEvent;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Lives in a "service" package so the business-rule rejection pointcut matches it. */
public class SampleService {

    @Audited
    @LogExecutionTime("sample.confirm")
    public AuditableOutcome confirm() {
        AuditEvent e = new AuditEvent(UUID.randomUUID(), "Reservation", UUID.randomUUID(),
                null, "SYSTEM", "REQUESTED", "CONFIRMED", "test", Instant.now());
        return () -> List.of(e);
    }

    @Audited
    public AuditableOutcome reject() {
        throw new BusinessRuleException(ErrorCode.BR_02);
    }
}
