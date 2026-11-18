package com.werkhaus.velvet.identity.service;

import java.util.Set;
import java.util.UUID;

/**
 * Confirms that venue IDs given to an agent belong to the organization. Venues live in
 * venue-service; the Feign-backed implementation replaces the placeholder in phase 3, when
 * venue-service gets its data model.
 */
public interface VenueOwnershipVerifier {

    /** @throws com.werkhaus.velvet.common.error.ApiException 400 if any venue is not in the org */
    void verify(UUID organizationId, Set<UUID> venueIds);
}
