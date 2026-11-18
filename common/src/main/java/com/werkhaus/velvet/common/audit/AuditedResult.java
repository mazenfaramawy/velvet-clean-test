package com.werkhaus.velvet.common.audit;

import java.util.List;

/**
 * Return value of an {@link Audited} service method: the business result plus the audit events
 * it produced. Controllers unwrap {@link #value()}; the aspect persists {@link #auditEvents()}.
 */
public record AuditedResult<T>(T value, List<AuditEvent> auditEvents) implements AuditableOutcome {

    public AuditedResult {
        auditEvents = List.copyOf(auditEvents);
    }

    public static <T> AuditedResult<T> of(T value, AuditEvent... events) {
        return new AuditedResult<>(value, List.of(events));
    }
}
