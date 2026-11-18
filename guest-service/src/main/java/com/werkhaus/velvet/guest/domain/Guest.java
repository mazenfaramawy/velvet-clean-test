package com.werkhaus.velvet.guest.domain;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * A guest profile. Guests never log in; they are identified by phone (E.164, unique per
 * organization) and created or matched when they book.
 */
@Entity
@Table(name = "guest")
public class Guest extends BaseEntity {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(name = "phone_e164", nullable = false, length = 16)
    private String phone;

    @Column(length = 254)
    private String email;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "category_id")
    private GuestCategory category;

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(name = "guest_tag_link",
            joinColumns = @JoinColumn(name = "guest_id"),
            inverseJoinColumns = @JoinColumn(name = "tag_id"))
    private Set<GuestTag> tags = new LinkedHashSet<>();

    @Column(name = "visit_count", nullable = false)
    private int visitCount;

    @Column(name = "no_show_count", nullable = false)
    private int noShowCount;

    @Column(name = "last_visit_at")
    private Instant lastVisitAt;

    @Column(nullable = false)
    private boolean blacklisted;

    @Column(name = "blacklisted_at")
    private Instant blacklistedAt;

    @Column(name = "blacklisted_by")
    private UUID blacklistedBy;

    @Column(name = "blacklist_reason", length = 300)
    private String blacklistReason;

    protected Guest() {
    }

    public Guest(UUID organizationId, String fullName, String phoneE164, String email) {
        this.organizationId = organizationId;
        this.fullName = fullName;
        this.phone = phoneE164;
        this.email = email;
    }

    public Guest withFixedId(UUID id) {
        assignId(id);
        return this;
    }

    // --- profile ----------------------------------------------------------------------------

    public void updateProfile(String fullName, String phoneE164, String email) {
        if (fullName != null) {
            this.fullName = fullName;
        }
        if (phoneE164 != null) {
            this.phone = phoneE164;
        }
        if (email != null) {
            this.email = email.isBlank() ? null : email;
        }
    }

    /** A returning guest who gave an email for the first time: keep it. Never overwrite silently. */
    public void fillEmailIfMissing(String email) {
        if (this.email == null && email != null && !email.isBlank()) {
            this.email = email;
        }
    }

    public void categorize(GuestCategory category) {
        this.category = category;
    }

    public void replaceTags(Collection<GuestTag> newTags) {
        tags.clear();
        tags.addAll(newTags);
    }

    // --- counters (driven by reservation outcomes) -------------------------------------------

    public void recordVisit(Instant at) {
        visitCount++;
        lastVisitAt = at;
    }

    public void recordNoShow() {
        noShowCount++;
    }

    // --- blacklist (BR-06, BR-09) -------------------------------------------------------------

    public void blacklist(UUID by, String reason, Instant at) {
        if (blacklisted) {
            throw new ApiException(ErrorCode.CONFLICT, "Guest is already blacklisted");
        }
        blacklisted = true;
        blacklistedAt = at;
        blacklistedBy = by;
        blacklistReason = reason;
    }

    public void unblacklist() {
        if (!blacklisted) {
            throw new ApiException(ErrorCode.CONFLICT, "Guest is not blacklisted");
        }
        blacklisted = false;
        blacklistedAt = null;
        blacklistedBy = null;
        blacklistReason = null;
    }

    public boolean isHighCaliber() {
        return category != null && category.isHighCaliber();
    }

    // --- read -------------------------------------------------------------------------------

    public UUID getOrganizationId() {
        return organizationId;
    }

    public String getFullName() {
        return fullName;
    }

    public String getPhone() {
        return phone;
    }

    public String getEmail() {
        return email;
    }

    public GuestCategory getCategory() {
        return category;
    }

    public Set<GuestTag> getTags() {
        return tags;
    }

    public int getVisitCount() {
        return visitCount;
    }

    public int getNoShowCount() {
        return noShowCount;
    }

    public Instant getLastVisitAt() {
        return lastVisitAt;
    }

    public boolean isBlacklisted() {
        return blacklisted;
    }

    public Instant getBlacklistedAt() {
        return blacklistedAt;
    }

    public UUID getBlacklistedBy() {
        return blacklistedBy;
    }

    public String getBlacklistReason() {
        return blacklistReason;
    }
}
