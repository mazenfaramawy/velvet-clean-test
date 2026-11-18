package com.werkhaus.velvet.venue.domain;

import com.werkhaus.velvet.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;

/** A part of the venue: indoor, outdoor, bar… Tables belong to exactly one area. */
@Entity
@Table(name = "area")
public class Area extends BaseEntity {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "venue_id", nullable = false, updatable = false)
    private UUID venueId;

    @Column(nullable = false, length = 60)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private AreaType type;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(nullable = false)
    private boolean active = true;

    protected Area() {
    }

    public Area(Venue venue, String name, AreaType type, int sortOrder) {
        this.organizationId = venue.getOrganizationId();
        this.venueId = venue.getId();
        this.name = name;
        this.type = type;
        this.sortOrder = sortOrder;
    }

    public Area withFixedId(UUID id) {
        assignId(id);
        return this;
    }

    public void update(String name, AreaType type, Integer sortOrder) {
        if (name != null) {
            this.name = name;
        }
        if (type != null) {
            this.type = type;
        }
        if (sortOrder != null) {
            this.sortOrder = sortOrder;
        }
    }

    public void archive() {
        active = false;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public UUID getVenueId() {
        return venueId;
    }

    public String getName() {
        return name;
    }

    public AreaType getType() {
        return type;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public boolean isActive() {
        return active;
    }
}
