package com.werkhaus.velvet.venue.domain;

import com.werkhaus.velvet.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;

/** The venue takes no bookings on this (venue-local) date, e.g. private event or holiday closure. */
@Entity
@Table(name = "blackout_date")
public class BlackoutDate extends BaseEntity {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "venue_id", nullable = false, updatable = false)
    private UUID venueId;

    @Column(nullable = false)
    private LocalDate date;

    @Column(length = 200)
    private String reason;

    protected BlackoutDate() {
    }

    public BlackoutDate(Venue venue, LocalDate date, String reason) {
        this.organizationId = venue.getOrganizationId();
        this.venueId = venue.getId();
        this.date = date;
        this.reason = reason;
    }

    public UUID getVenueId() {
        return venueId;
    }

    public LocalDate getDate() {
        return date;
    }

    public String getReason() {
        return reason;
    }
}
