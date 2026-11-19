package com.werkhaus.velvet.reservation.domain;

import com.werkhaus.velvet.common.audit.AuditEvent;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Every status change: who (staff / super admin / public / system), from, to, when and why. */
@Entity
@Table(name = "reservation_audit")
public class ReservationAuditEntry {

    @Id
    private UUID id = UUID.randomUUID();

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "reservation_id", nullable = false)
    private UUID reservationId;

    @Column(name = "actor_id")
    private UUID actorId;

    @Column(name = "actor_type", nullable = false, length = 16)
    private String actorType;

    @Column(name = "from_status", length = 16)
    private String fromStatus;

    @Column(name = "to_status", length = 16)
    private String toStatus;

    @Column(length = 500)
    private String reason;

    @Column(name = "correlation_id", length = 64)
    private String correlationId;

    @Column(nullable = false)
    private Instant at;

    protected ReservationAuditEntry() {
    }

    public static ReservationAuditEntry from(AuditEvent e, String correlationId) {
        ReservationAuditEntry a = new ReservationAuditEntry();
        a.organizationId = e.organizationId();
        a.reservationId = e.entityId();
        a.actorId = e.actorId();
        a.actorType = e.actorType();
        a.fromStatus = e.fromState();
        a.toStatus = e.toState();
        a.reason = e.reason();
        a.correlationId = correlationId;
        a.at = e.at();
        return a;
    }

    public UUID getReservationId() {
        return reservationId;
    }

    public UUID getActorId() {
        return actorId;
    }

    public String getActorType() {
        return actorType;
    }

    public String getFromStatus() {
        return fromStatus;
    }

    public String getToStatus() {
        return toStatus;
    }

    public String getReason() {
        return reason;
    }

    public Instant getAt() {
        return at;
    }
}
