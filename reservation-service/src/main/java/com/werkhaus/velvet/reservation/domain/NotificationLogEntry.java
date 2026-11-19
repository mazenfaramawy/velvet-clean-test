package com.werkhaus.velvet.reservation.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** What was sent to a guest, through which channel, and whether it worked. */
@Entity
@Table(name = "notification_log")
public class NotificationLogEntry {

    @Id
    private UUID id = UUID.randomUUID();

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "reservation_id", nullable = false)
    private UUID reservationId;

    @Column(nullable = false, length = 24)
    private String kind;

    @Column(nullable = false, length = 16)
    private String channel;

    @Column(length = 254)
    private String recipient;

    @Column(length = 150)
    private String subject;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(length = 500)
    private String detail;

    @Column(nullable = false)
    private Instant at;

    protected NotificationLogEntry() {
    }

    public NotificationLogEntry(UUID organizationId, UUID reservationId, String kind, String channel, String recipient,
                                String subject, String status, String detail, Instant at) {
        this.organizationId = organizationId;
        this.reservationId = reservationId;
        this.kind = kind;
        this.channel = channel;
        this.recipient = recipient;
        this.subject = subject;
        this.status = status;
        this.detail = detail == null || detail.length() <= 500 ? detail : detail.substring(0, 500);
        this.at = at;
    }

    public UUID getReservationId() {
        return reservationId;
    }

    public String getKind() {
        return kind;
    }

    public String getChannel() {
        return channel;
    }

    public String getRecipient() {
        return recipient;
    }

    public String getSubject() {
        return subject;
    }

    public String getStatus() {
        return status;
    }

    public String getDetail() {
        return detail;
    }

    public Instant getAt() {
        return at;
    }
}
