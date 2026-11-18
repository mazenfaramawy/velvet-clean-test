package com.werkhaus.velvet.identity.domain;

import com.werkhaus.velvet.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;

/** A client group (e.g. a restaurant group). Owns venues, staff and all business data. */
@Entity
@Table(name = "organization")
public class Organization extends BaseEntity {

    public static final int DEFAULT_NO_SHOW_THRESHOLD = 3;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, length = 60, unique = true)
    private String slug;

    @Column(nullable = false, length = 64)
    private String timezone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private OrganizationStatus status = OrganizationStatus.ACTIVE;

    /** BR-09: guests are auto-blacklisted after this many no-shows. */
    @Column(name = "no_show_blacklist_threshold", nullable = false)
    private int noShowBlacklistThreshold = DEFAULT_NO_SHOW_THRESHOLD;

    protected Organization() {
    }

    public Organization(String name, String slug, String timezone) {
        this.name = name;
        this.slug = slug;
        this.timezone = timezone;
    }

    /** Fixed IDs are only used by the demo seed so other services can reference them. */
    public static Organization withId(UUID id, String name, String slug, String timezone) {
        Organization org = new Organization(name, slug, timezone);
        org.assignId(id);
        return org;
    }

    public String getName() {
        return name;
    }

    public void rename(String name) {
        this.name = name;
    }

    public String getSlug() {
        return slug;
    }

    public String getTimezone() {
        return timezone;
    }

    public void changeTimezone(String timezone) {
        this.timezone = timezone;
    }

    public OrganizationStatus getStatus() {
        return status;
    }

    public void changeStatus(OrganizationStatus status) {
        this.status = status;
    }

    public boolean isActive() {
        return status == OrganizationStatus.ACTIVE;
    }

    public int getNoShowBlacklistThreshold() {
        return noShowBlacklistThreshold;
    }

    public void changeNoShowBlacklistThreshold(int threshold) {
        this.noShowBlacklistThreshold = threshold;
    }
}
