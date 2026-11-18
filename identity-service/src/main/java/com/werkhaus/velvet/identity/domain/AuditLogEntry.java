package com.werkhaus.velvet.identity.domain;

import com.werkhaus.velvet.common.audit.AuditEvent;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Who did what to which staff account / organization / invite code, and why. */
@Entity
@Table(name = "audit_log")
public class AuditLogEntry {

    @Id
    private UUID id = UUID.randomUUID();

    @Column(name = "organization_id")
    private UUID organizationId;

    @Column(name = "entity_type", nullable = false, length = 40)
    private String entityType;

    @Column(name = "entity_id", nullable = false)
    private UUID entityId;

    @Column(name = "actor_id")
    private UUID actorId;

    @Column(name = "actor_type", nullable = false, length = 16)
    private String actorType;

    @Column(name = "from_state", length = 40)
    private String fromState;

    @Column(name = "to_state", length = 40)
    private String toState;

    @Column(length = 500)
    private String reason;

    @Column(name = "correlation_id", length = 64)
    private String correlationId;

    @Column(nullable = false)
    private Instant at;

    protected AuditLogEntry() {
    }

    public static AuditLogEntry from(AuditEvent e, String correlationId) {
        AuditLogEntry entry = new AuditLogEntry();
        entry.organizationId = e.organizationId();
        entry.entityType = e.entityType();
        entry.entityId = e.entityId();
        entry.actorId = e.actorId();
        entry.actorType = e.actorType();
        entry.fromState = e.fromState();
        entry.toState = e.toState();
        entry.reason = e.reason();
        entry.correlationId = correlationId;
        entry.at = e.at();
        return entry;
    }

    public UUID getEntityId() {
        return entityId;
    }

    public String getEntityType() {
        return entityType;
    }

    public String getActorType() {
        return actorType;
    }

    public UUID getActorId() {
        return actorId;
    }

    public String getFromState() {
        return fromState;
    }

    public String getToState() {
        return toState;
    }

    public String getReason() {
        return reason;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public Instant getAt() {
        return at;
    }
}
