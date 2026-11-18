package com.werkhaus.velvet.identity.service;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.identity.client.VenueClient;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Asks venue-service which venues belong to the organization before assigning them. If
 * venue-service is down the call fails with 503 and the assignment is not saved.
 */
@Component
class RemoteVenueOwnershipVerifier implements VenueOwnershipVerifier {

    private final VenueClient venues;

    RemoteVenueOwnershipVerifier(VenueClient venues) {
        this.venues = venues;
    }

    @Override
    public void verify(UUID organizationId, Set<UUID> venueIds) {
        if (venueIds == null || venueIds.isEmpty()) {
            return;
        }
        Set<UUID> owned = venues.ownership(new VenueClient.Ownership(venueIds)).venueIds();
        Set<UUID> foreign = new LinkedHashSet<>(venueIds);
        foreign.removeAll(owned);
        if (!foreign.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Some venues do not belong to this organization",
                    Map.of("venueIds", "unknown venues: " + foreign));
        }
    }
}
