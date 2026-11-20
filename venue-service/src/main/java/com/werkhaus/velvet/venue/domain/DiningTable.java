package com.werkhaus.velvet.venue.domain;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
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

    /** Position on the area's plan, in % (x, width of the plan's width; y, height of its height). Null: not placed. */
    @Column(name = "pos_x", precision = 5, scale = 2)
    private BigDecimal posX;

    @Column(name = "pos_y", precision = 5, scale = 2)
    private BigDecimal posY;

    @Column(precision = 5, scale = 2)
    private BigDecimal width;

    @Column(precision = 5, scale = 2)
    private BigDecimal height;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8)
    private TableShape shape = TableShape.SQUARE;

    @Column(nullable = false)
    private int rotation;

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

    /** Moving to another area takes the table off the plan: its spot belonged to the old area's drawing. */
    public void moveTo(Area area) {
        if (!area.getId().equals(areaId)) {
            unplace();
        }
        this.areaId = area.getId();
    }

    /**
     * Puts the table on its area's plan. Sizes are 1–60 % and the table must lie inside the plan;
     * rotation is normalised to 0–359°.
     */
    public void place(BigDecimal x, BigDecimal y, BigDecimal w, BigDecimal h, TableShape shape, int rotation) {
        BigDecimal px = pct(x), py = pct(y), pw = pct(w), ph = pct(h);
        Map<String, Object> errors = new java.util.LinkedHashMap<>();
        if (pw.compareTo(BigDecimal.ONE) < 0 || pw.compareTo(MAX_SIZE) > 0) {
            errors.put("width", "must be between 1 and 60");
        }
        if (ph.compareTo(BigDecimal.ONE) < 0 || ph.compareTo(MAX_SIZE) > 0) {
            errors.put("height", "must be between 1 and 60");
        }
        if (px.signum() < 0 || px.add(pw).compareTo(HUNDRED) > 0) {
            errors.put("x", "the table must lie inside the plan");
        }
        if (py.signum() < 0 || py.add(ph).compareTo(HUNDRED) > 0) {
            errors.put("y", "the table must lie inside the plan");
        }
        if (!errors.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Table " + label + " doesn't fit on the plan", errors);
        }
        this.posX = px;
        this.posY = py;
        this.width = pw;
        this.height = ph;
        this.shape = shape == null ? TableShape.SQUARE : shape;
        this.rotation = Math.floorMod(rotation, 360);
    }

    public void unplace() {
        posX = null;
        posY = null;
        width = null;
        height = null;
        rotation = 0;
    }

    public boolean isPlaced() {
        return posX != null;
    }

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final BigDecimal MAX_SIZE = BigDecimal.valueOf(60);

    private static BigDecimal pct(BigDecimal v) {
        if (v == null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Position and size are required", Map.of());
        }
        return v.setScale(2, RoundingMode.HALF_UP);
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

    public BigDecimal getPosX() {
        return posX;
    }

    public BigDecimal getPosY() {
        return posY;
    }

    public BigDecimal getWidth() {
        return width;
    }

    public BigDecimal getHeight() {
        return height;
    }

    public TableShape getShape() {
        return shape;
    }

    public int getRotation() {
        return rotation;
    }
}
