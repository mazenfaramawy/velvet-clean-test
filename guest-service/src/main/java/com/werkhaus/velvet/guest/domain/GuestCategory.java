package com.werkhaus.velvet.guest.domain;

import com.werkhaus.velvet.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;

/** VIP, Regular, … One per guest. "High caliber" categories get automatic confirmation. */
@Entity
@Table(name = "guest_category")
public class GuestCategory extends BaseEntity {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(nullable = false, length = 40)
    private String name;

    @Column(nullable = false, length = 7)
    private String color;

    @Column(name = "high_caliber", nullable = false)
    private boolean highCaliber;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    protected GuestCategory() {
    }

    public GuestCategory(UUID organizationId, String name, String color, boolean highCaliber, int sortOrder) {
        this.organizationId = organizationId;
        this.name = name;
        this.color = color;
        this.highCaliber = highCaliber;
        this.sortOrder = sortOrder;
    }

    public GuestCategory withFixedId(UUID id) {
        assignId(id);
        return this;
    }

    public void update(String name, String color, Boolean highCaliber, Integer sortOrder) {
        if (name != null) {
            this.name = name;
        }
        if (color != null) {
            this.color = color;
        }
        if (highCaliber != null) {
            this.highCaliber = highCaliber;
        }
        if (sortOrder != null) {
            this.sortOrder = sortOrder;
        }
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public String getName() {
        return name;
    }

    public String getColor() {
        return color;
    }

    public boolean isHighCaliber() {
        return highCaliber;
    }

    public int getSortOrder() {
        return sortOrder;
    }
}
