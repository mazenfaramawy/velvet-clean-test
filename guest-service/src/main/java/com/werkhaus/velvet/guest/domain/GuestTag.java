package com.werkhaus.velvet.guest.domain;

import com.werkhaus.velvet.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;

/** A label staff (admins and agents) put on guests to filter them later. */
@Entity
@Table(name = "guest_tag")
public class GuestTag extends BaseEntity {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(nullable = false, length = 40)
    private String name;

    @Column(nullable = false, length = 7)
    private String color;

    @Column(name = "created_by")
    private UUID createdBy;

    protected GuestTag() {
    }

    public GuestTag(UUID organizationId, String name, String color, UUID createdBy) {
        this.organizationId = organizationId;
        this.name = name;
        this.color = color;
        this.createdBy = createdBy;
    }

    public GuestTag withFixedId(UUID id) {
        assignId(id);
        return this;
    }

    public void update(String name, String color) {
        if (name != null) {
            this.name = name;
        }
        if (color != null) {
            this.color = color;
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
}
