package com.werkhaus.velvet.event.domain;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.UUID;

/**
 * An event at a venue (e.g. "Friday Late"). Times are venue-local; an end time at or before the
 * start means the event runs past midnight. Its date is the venue-local date it starts on.
 */
@Entity
@Table(name = "event")
public class Event extends BaseEntity {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "venue_id", nullable = false, updatable = false)
    private UUID venueId;

    @Column(name = "venue_name", nullable = false, length = 120)
    private String venueName;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(length = 1000)
    private String description;

    @Column(name = "event_date", nullable = false)
    private LocalDate eventDate;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    @Column(nullable = false, length = 64)
    private String timezone;

    @Column(nullable = false)
    private int capacity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private EventStatus status = EventStatus.ACTIVE;

    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    @Version
    private int version;

    protected Event() {
    }

    public Event(UUID organizationId, UUID venueId, String venueName, String name, String description,
                 LocalDate date, LocalTime start, LocalTime end, String timezone, int capacity, UUID createdBy) {
        this.organizationId = organizationId;
        this.venueId = venueId;
        this.venueName = venueName;
        this.name = name;
        this.description = description;
        this.timezone = timezone;
        this.capacity = capacity;
        this.createdBy = createdBy;
        reschedule(date, start, end);
    }

    public Event withFixedId(UUID id) {
        assignId(id);
        return this;
    }

    public void reschedule(LocalDate date, LocalTime start, LocalTime end) {
        ZoneId zone = ZoneId.of(timezone);
        this.eventDate = date;
        this.startsAt = date.atTime(start).atZone(zone).toInstant();
        this.endsAt = (end.isAfter(start) ? date : date.plusDays(1)).atTime(end).atZone(zone).toInstant();
    }

    public void update(String name, String description, Integer capacity, int issuedAdmits) {
        if (name != null) {
            this.name = name;
        }
        if (description != null) {
            this.description = description.isBlank() ? null : description;
        }
        if (capacity != null) {
            if (capacity < issuedAdmits) {
                throw new ApiException(ErrorCode.CONFLICT, issuedAdmits + " people already hold passes",
                        java.util.Map.of("capacity", "must be at least " + issuedAdmits));
            }
            this.capacity = capacity;
        }
    }

    public void cancel() {
        if (status == EventStatus.CANCELLED) {
            throw new ApiException(ErrorCode.CONFLICT, "Event is already cancelled");
        }
        status = EventStatus.CANCELLED;
    }

    /**
     * BR-11, date part: a pass works on the event's date (venue-local), and, for events that run
     * past midnight, until the event ends.
     */
    public boolean admitsOn(Instant now) {
        LocalDate today = LocalDate.ofInstant(now, ZoneId.of(timezone));
        return today.equals(eventDate) || (today.equals(eventDate.plusDays(1)) && now.isBefore(endsAt));
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public UUID getVenueId() {
        return venueId;
    }

    public String getVenueName() {
        return venueName;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public LocalDate getEventDate() {
        return eventDate;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getEndsAt() {
        return endsAt;
    }

    public String getTimezone() {
        return timezone;
    }

    public int getCapacity() {
        return capacity;
    }

    public EventStatus getStatus() {
        return status;
    }

    public boolean isActive() {
        return status == EventStatus.ACTIVE;
    }
}
