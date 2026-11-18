package com.werkhaus.velvet.common.audit;

import java.util.List;

/** Return type of {@link Audited} methods: exposes the audit events the operation produced. */
public interface AuditableOutcome {

    List<AuditEvent> auditEvents();
}
