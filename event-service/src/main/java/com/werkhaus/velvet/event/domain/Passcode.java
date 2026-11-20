package com.werkhaus.velvet.event.domain;

import com.werkhaus.velvet.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.Locale;
import java.util.UUID;

/**
 * A code a guest types on the event page ("I have a passcode") to unlock a hidden ticket type,
 * e.g. a guest-list or promoter code. Optional usage limit; a rejected request gives its use back.
 * Uses are counted with conditional UPDATEs in the repository, so a limit holds under load.
 */
@Entity
@Table(name = "event_passcode")
public class Passcode extends BaseEntity {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "event_id", nullable = false, updatable = false)
    private UUID eventId;

    @Column(name = "ticket_type_id", nullable = false)
    private UUID ticketTypeId;

    @Column(nullable = false, length = 32, updatable = false)
    private String code;

    @Column(length = 200)
    private String note;

    @Column(name = "max_uses")
    private Integer maxUses;

    @Column(nullable = false)
    private int uses;

    @Column(nullable = false)
    private boolean active = true;

    protected Passcode() {
    }

    public Passcode(Event event, TicketType unlocks, String code, String note, Integer maxUses) {
        this.organizationId = event.getOrganizationId();
        this.eventId = event.getId();
        this.ticketTypeId = unlocks.getId();
        this.code = normalise(code);
        update(note, maxUses, null);
    }

    public static String normalise(String code) {
        return code == null ? "" : code.strip().toUpperCase(Locale.ROOT).replaceAll("\\s+", "-");
    }

    public void update(String note, Integer maxUses, Boolean active) {
        if (note != null) {
            this.note = note.isBlank() ? null : note.strip();
        }
        if (maxUses != null) {
            this.maxUses = maxUses < 1 ? null : Math.max(maxUses, uses);
        }
        if (active != null) {
            this.active = active;
        }
    }

    public boolean usable() {
        return active && (maxUses == null || uses < maxUses);
    }

    public UUID getEventId() {
        return eventId;
    }

    public UUID getTicketTypeId() {
        return ticketTypeId;
    }

    public String getCode() {
        return code;
    }

    public String getNote() {
        return note;
    }

    public Integer getMaxUses() {
        return maxUses;
    }

    public int getUses() {
        return uses;
    }

    public boolean isActive() {
        return active;
    }
}
