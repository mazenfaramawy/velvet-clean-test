package com.werkhaus.velvet.common.audit;

/** Where audit events go. Each service that audits provides one (e.g. a JPA-backed audit_log). */
public interface AuditSink {

    void record(AuditEvent event);
}
