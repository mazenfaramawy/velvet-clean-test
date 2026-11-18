package com.werkhaus.velvet.identity.service;

import java.util.Set;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Component;

/**
 * PHASE 2 PLACEHOLDER: accepts any venue ID because venue-service has no venues yet.
 * Replaced by a Feign call to venue-service in phase 3.
 */
@Component
@ConditionalOnMissingBean(value = VenueOwnershipVerifier.class, ignored = PendingVenueOwnershipVerifier.class)
class PendingVenueOwnershipVerifier implements VenueOwnershipVerifier {

    @Override
    public void verify(UUID organizationId, Set<UUID> venueIds) {
        // intentionally empty until venue-service exposes /internal/venues/ownership (phase 3)
    }
}
