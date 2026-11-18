package com.werkhaus.velvet.common.audit;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a method whose successful return must be written to the audit log.
 * The method must return an {@link AuditableOutcome}; {@code AuditAspect} hands its events to
 * the service's {@link AuditSink} (e.g. reservation-service persists to {@code audit_log}).
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Audited {
}
