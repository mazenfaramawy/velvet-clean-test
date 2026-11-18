package com.werkhaus.velvet.venue.domain;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.Map;
import java.util.UUID;

/** A table. BR-04: a party fits if minSeats ≤ partySize ≤ maxSeats. */
@Entity
@Table(name = "dining_table")
public class DiningTable extends BaseEntity {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "venue_id", nullable = false, updatable = false)
    private UUID venueId;

    @Column(name = "area_id", nullable = false)
    private UUID areaId;

    @Column(nullable = false, length = 20)
    private String label;

    @Column(name = "min_seats", nullable = false)
    private int minSeats;

    @Column(name = "max_seats", nullable = false)
    private int maxSeats;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(nullable = false)
    private boolean active = true;

    protected DiningTable() {
    }

    public DiningTable(Area area, String label, int minSeats, int maxSeats, int sortOrder) {
        this.organizationId = area.getOrganizationId();
        this.venueId = area.getVenueId();
        this.areaId = area.getId();
        this.label = label;
        this.sortOrder = sortOrder;
        resize(minSeats, maxSeats);
    }

    public DiningTable withFixedId(UUID id) {
        assignId(id);
        return this;
    }

    public void resize(int minSeats, int maxSeats) {
        if (minSeats < 1 || maxSeats < minSeats) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Seats must satisfy 1 ≤ min ≤ max",
                    Map.of("maxSeats", "must be greater than or equal to minSeats"));
        }
        this.minSeats = minSeats;
        this.maxSeats = maxSeats;
    }

    public void moveTo(Area area) {
        this.areaId = area.getId();
    }

    public void relabel(String label, Integer sortOrder) {
        if (label != null) {
            this.label = label;
        }
        if (sortOrder != null) {
            this.sortOrder = sortOrder;
        }
    }

    public boolean fits(int partySize) {
        return partySize >= minSeats && partySize <= maxSeats;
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

    public UUID getAreaId() {
        return areaId;
    }

    public String getLabel() {
        return label;
    }

    public int getMinSeats() {
        return minSeats;
    }

    public int getMaxSeats() {
        return maxSeats;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public boolean isActive() {
        return active;
    }
}
