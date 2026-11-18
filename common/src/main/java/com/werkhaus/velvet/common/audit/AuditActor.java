package com.werkhaus.velvet.common.audit;

import com.werkhaus.velvet.common.security.CurrentUser;
import com.werkhaus.velvet.common.security.VelvetPrincipal;
import java.time.Clock;
import java.util.UUID;

/**
 * Builds audit events for "the person doing this right now": STAFF, SUPER_ADMIN (always flagged,
 * since they act inside someone else's organization), PUBLIC (no login) or SYSTEM (automatic rules).
 */
public class AuditActor {

    public static final String STAFF = "STAFF";
    public static final String SUPER_ADMIN = "SUPER_ADMIN";
    public static final String PUBLIC = "PUBLIC";
    public static final String SYSTEM = "SYSTEM";

    private final CurrentUser currentUser;
    private final Clock clock;

    public AuditActor(CurrentUser currentUser, Clock clock) {
        this.currentUser = currentUser;
        this.clock = clock;
    }

    public AuditEvent event(UUID organizationId, String entityType, UUID entityId, String from, String to, String reason) {
        VelvetPrincipal p = currentUser.find().orElse(null);
        String type = p == null ? PUBLIC : p.isSuperAdmin() ? SUPER_ADMIN : STAFF;
        return new AuditEvent(organizationId, entityType, entityId, p == null ? null : p.userId(), type,
                from, to, reason, clock.instant());
    }

    public AuditEvent systemEvent(UUID organizationId, String entityType, UUID entityId, String from, String to, String reason) {
        return new AuditEvent(organizationId, entityType, entityId, null, SYSTEM, from, to, reason, clock.instant());
    }

    public UUID userId() {
        return currentUser.principal().userId();
    }
}
