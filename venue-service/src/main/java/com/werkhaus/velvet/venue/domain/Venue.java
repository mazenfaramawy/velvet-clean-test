package com.werkhaus.velvet.venue.domain;

import com.werkhaus.velvet.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.ZoneId;
import java.util.UUID;

/** A restaurant / lounge / club. Holds its booking policy; reservations are evaluated in its time zone. */
@Entity
@Table(name = "venue")
public class Venue extends BaseEntity {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, length = 60)
    private String slug;

    @Column(nullable = false, length = 64)
    private String timezone;

    @Column(length = 500)
    private String description;

    @Column(length = 250)
    private String address;

    @Column(length = 20)
    private String phone;

    /** Max covers per slot (BR-02) unless the slot overrides it. */
    @Column(nullable = false)
    private int capacity;

    /** BR-05: bookable from today up to this many days ahead. */
    @Column(name = "booking_window_days", nullable = false)
    private int bookingWindowDays = 30;

    /** BR-08: a confirmed guest becomes a no-show this long after their arrival time. */
    @Column(name = "no_show_grace_minutes", nullable = false)
    private int noShowGraceMinutes = 15;

    /** Requests from guests in a "high caliber" category are confirmed automatically when there is room. */
    @Column(name = "auto_confirm_high_caliber", nullable = false)
    private boolean autoConfirmHighCaliber = true;

    @Column(nullable = false)
    private boolean active = true;

    protected Venue() {
    }

    public Venue(UUID organizationId, String name, String slug, String timezone, int capacity) {
        this.organizationId = organizationId;
        this.name = name;
        this.slug = slug;
        this.timezone = timezone;
        this.capacity = capacity;
    }

    public Venue withFixedId(UUID id) {
        assignId(id);
        return this;
    }

    public void updateDetails(String name, String slug, String description, String address, String phone) {
        if (name != null) {
            this.name = name;
        }
        if (slug != null) {
            this.slug = slug;
        }
        this.description = description == null ? this.description : description;
        this.address = address == null ? this.address : address;
        this.phone = phone == null ? this.phone : phone;
    }

    public void updatePolicy(String timezone, int capacity, int bookingWindowDays, int noShowGraceMinutes,
                             boolean autoConfirmHighCaliber) {
        this.timezone = timezone;
        this.capacity = capacity;
        this.bookingWindowDays = bookingWindowDays;
        this.noShowGraceMinutes = noShowGraceMinutes;
        this.autoConfirmHighCaliber = autoConfirmHighCaliber;
    }

    public void archive() {
        active = false;
    }

    public void restore() {
        active = true;
    }

    public ZoneId zone() {
        return ZoneId.of(timezone);
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public String getName() {
        return name;
    }

    public String getSlug() {
        return slug;
    }

    public String getTimezone() {
        return timezone;
    }

    public String getDescription() {
        return description;
    }

    public String getAddress() {
        return address;
    }

    public String getPhone() {
        return phone;
    }

    public int getCapacity() {
        return capacity;
    }

    public int getBookingWindowDays() {
        return bookingWindowDays;
    }

    public int getNoShowGraceMinutes() {
        return noShowGraceMinutes;
    }

    public boolean isAutoConfirmHighCaliber() {
        return autoConfirmHighCaliber;
    }

    public boolean isActive() {
        return active;
    }
}
