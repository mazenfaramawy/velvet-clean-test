package com.werkhaus.velvet.event.domain;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import java.util.UUID;

/**
 * A kind of ticket for an event: "Early bird 600", "Tier 800", "FOC" (price 0). A hidden type only
 * appears to guests who enter one of its passcodes. Capacity is optional; without it the type shares
 * the event's places.
 */
@Entity
@Table(name = "event_ticket_type")
public class TicketType extends BaseEntity {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "event_id", nullable = false, updatable = false)
    private UUID eventId;

    @Column(nullable = false, length = 60)
    private String name;

    @Column(length = 300)
    private String description;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price = BigDecimal.ZERO;

    private Integer capacity;

    @Column(name = "max_per_request", nullable = false)
    private int maxPerRequest = 10;

    @Column(nullable = false)
    private boolean hidden;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(nullable = false)
    private boolean active = true;

    @Version
    private int version;

    protected TicketType() {
    }

    public TicketType(Event event, String name, String description, BigDecimal price, Integer capacity, int maxPerRequest,
                      boolean hidden, int sortOrder) {
        this.organizationId = event.getOrganizationId();
        this.eventId = event.getId();
        this.sortOrder = sortOrder;
        update(name, description, price, capacity, maxPerRequest, hidden, null, 0);
    }

    /** Every argument optional (null = unchanged); capacity can't drop below tickets already given out. */
    public void update(String name, String description, BigDecimal price, Integer capacity, Integer maxPerRequest,
                       Boolean hidden, Boolean active, int issued) {
        if (name != null) {
            this.name = name.strip();
        }
        if (description != null) {
            this.description = description.isBlank() ? null : description.strip();
        }
        if (price != null) {
            if (price.signum() < 0) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, null, Map.of("price", "can't be negative"));
            }
            this.price = price.setScale(2, RoundingMode.HALF_UP);
        }
        if (capacity != null) {
            int value = capacity;
            if (value < 1) {
                this.capacity = null; // 0 / negative from a form means "no own limit"
            } else if (value < issued) {
                throw new ApiException(ErrorCode.CONFLICT, issued + " of these tickets are already given out",
                        Map.of("capacity", "must be at least " + issued));
            } else {
                this.capacity = value;
            }
        }
        if (maxPerRequest != null) {
            this.maxPerRequest = maxPerRequest;
        }
        if (hidden != null) {
            this.hidden = hidden;
        }
        if (active != null) {
            this.active = active;
        }
    }

    public boolean isFree() {
        return price.signum() == 0;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public UUID getEventId() {
        return eventId;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public Integer getCapacity() {
        return capacity;
    }

    public int getMaxPerRequest() {
        return maxPerRequest;
    }

    public boolean isHidden() {
        return hidden;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public boolean isActive() {
        return active;
    }
}
