package com.werkhaus.velvet.venue.domain;

import com.werkhaus.velvet.common.persistence.BaseEntity;
import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Table;
import java.util.UUID;

/** The drawing behind an area's floor plan (PNG or JPEG), at most one per area. */
@Entity
@Table(name = "area_plan")
public class AreaPlan extends BaseEntity {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "venue_id", nullable = false, updatable = false)
    private UUID venueId;

    @Column(name = "area_id", nullable = false, updatable = false)
    private UUID areaId;

    @Column(name = "content_type", nullable = false, length = 20)
    private String contentType;

    @Column(name = "width_px", nullable = false)
    private int widthPx;

    @Column(name = "height_px", nullable = false)
    private int heightPx;

    @Basic(fetch = FetchType.LAZY)
    @Column(nullable = false, columnDefinition = "bytea")
    private byte[] image;

    protected AreaPlan() {
    }

    public AreaPlan(Area area) {
        this.organizationId = area.getOrganizationId();
        this.venueId = area.getVenueId();
        this.areaId = area.getId();
    }

    public void replace(String contentType, int widthPx, int heightPx, byte[] image) {
        this.contentType = contentType;
        this.widthPx = widthPx;
        this.heightPx = heightPx;
        this.image = image;
    }

    public UUID getVenueId() {
        return venueId;
    }

    public UUID getAreaId() {
        return areaId;
    }

    public String getContentType() {
        return contentType;
    }

    public int getWidthPx() {
        return widthPx;
    }

    public int getHeightPx() {
        return heightPx;
    }

    public byte[] getImage() {
        return image;
    }
}
