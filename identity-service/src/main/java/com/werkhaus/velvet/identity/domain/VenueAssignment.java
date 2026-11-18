package com.werkhaus.velvet.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

/**
 * An AGENT may work at this venue. {@code venueId} points into venue-service (no cross-schema FK;
 * venue-service validates ownership when assignments are made).
 */
@Entity
@Table(name = "venue_assignment")
public class VenueAssignment {

    @EmbeddedId
    private Key id;

    @MapsId("userId")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private StaffUser user;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected VenueAssignment() {
    }

    VenueAssignment(StaffUser user, UUID venueId) {
        this.user = user;
        this.id = new Key(user.getId(), venueId);
        this.organizationId = user.getOrganizationId();
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public UUID getVenueId() {
        return id.venueId;
    }

    @Embeddable
    public static class Key implements Serializable {
        @Column(name = "user_id")
        private UUID userId;

        @Column(name = "venue_id")
        private UUID venueId;

        protected Key() {
        }

        Key(UUID userId, UUID venueId) {
            this.userId = userId;
            this.venueId = venueId;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Key k && k.userId.equals(userId) && k.venueId.equals(venueId);
        }

        @Override
        public int hashCode() {
            return 31 * userId.hashCode() + venueId.hashCode();
        }
    }
}
