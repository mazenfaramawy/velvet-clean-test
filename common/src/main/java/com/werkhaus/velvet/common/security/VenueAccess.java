package com.werkhaus.velvet.common.security;

import java.util.UUID;

/**
 * Exposed as the bean {@code venueAccess} for method security:
 * <pre>{@code @PreAuthorize("@venueAccess.canAccess(#venueId)")}</pre>
 * AGENTs pass only for their assigned venues. Whether the venue belongs to the caller's
 * organization is enforced by the org-scoped query that follows (which answers 404 otherwise).
 */
public class VenueAccess {

    private final CurrentUser currentUser;

    public VenueAccess(CurrentUser currentUser) {
        this.currentUser = currentUser;
    }

    public boolean canAccess(UUID venueId) {
        return currentUser.find().map(p -> p.canAccessVenue(venueId)).orElse(false);
    }
}
