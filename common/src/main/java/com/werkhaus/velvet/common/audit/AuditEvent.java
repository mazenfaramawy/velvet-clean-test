package com.werkhaus.velvet.common.audit;

import java.time.Instant;
import java.util.UUID;

/**
 * One audit entry: who changed what, from which state to which, when and why.
 *
 * @param actorId   staff user ID; null for PUBLIC or SYSTEM actors
 * @param actorType STAFF, SUPER_ADMIN, PUBLIC or SYSTEM
 */
public record AuditEvent(
        UUID organizationId,
        String entityType,
        UUID entityId,
        UUID actorId,
        String actorType,
        String fromState,
        String toState,
        String reason,
        Instant at) {
}
