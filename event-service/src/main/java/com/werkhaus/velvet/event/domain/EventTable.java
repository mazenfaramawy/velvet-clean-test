package com.werkhaus.velvet.event.domain;

import com.werkhaus.velvet.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.UUID;

/** A table given to one group for an event night: a request's whole group, or a pass issued by hand. */
@Entity
@Table(name = "event_table")
public class EventTable extends BaseEntity {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "event_id", nullable = false, updatable = false)
    private UUID eventId;

    @Column(name = "table_id", nullable = false, updatable = false)
    private UUID tableId;

    @Column(name = "table_label", nullable = false, length = 20)
    private String tableLabel;

    @Column(name = "area_name", length = 60)
    private String areaName;

    @Column(name = "request_id")
    private UUID requestId;

    @Column(name = "pass_id")
    private UUID passId;

    @Column(name = "assigned_by")
    private UUID assignedBy;

    protected EventTable() {
    }

    private EventTable(Event event, UUID tableId, String tableLabel, String areaName, UUID requestId, UUID passId, UUID by) {
        this.organizationId = event.getOrganizationId();
        this.eventId = event.getId();
        this.tableId = Objects.requireNonNull(tableId);
        this.tableLabel = tableLabel;
        this.areaName = areaName;
        this.requestId = requestId;
        this.passId = passId;
        this.assignedBy = by;
    }

    public static EventTable forRequest(Event event, UUID tableId, String label, String area, UUID requestId, UUID by) {
        return new EventTable(event, tableId, label, area, Objects.requireNonNull(requestId), null, by);
    }

    public static EventTable forPass(Event event, UUID tableId, String label, String area, UUID passId, UUID by) {
        return new EventTable(event, tableId, label, area, null, Objects.requireNonNull(passId), by);
    }

    /** Same group: same request, or same hand-issued pass. */
    public boolean heldBy(UUID requestId, UUID passId) {
        return requestId != null ? requestId.equals(this.requestId) : passId != null && passId.equals(this.passId);
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public UUID getEventId() {
        return eventId;
    }

    public UUID getTableId() {
        return tableId;
    }

    public String getTableLabel() {
        return tableLabel;
    }

    public String getAreaName() {
        return areaName;
    }

    public UUID getRequestId() {
        return requestId;
    }

    public UUID getPassId() {
        return passId;
    }
}
