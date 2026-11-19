package com.werkhaus.velvet.common.security;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The authenticated staff member, built from a validated access token.
 *
 * @param organizationId the user's own organization; empty for SUPER_ADMIN
 * @param venueIds       venues an AGENT is assigned to; ignored for ADMIN/SUPER_ADMIN
 */
public record VelvetPrincipal(
        UUID userId,
        Optional<UUID> organizationId,
        Role role,
        Set<UUID> venueIds,
        String name,
        String email) {

    public VelvetPrincipal {
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(role, "role");
        organizationId = organizationId == null ? Optional.empty() : organizationId;
        venueIds = venueIds == null ? Set.of() : Set.copyOf(venueIds);
        if (role != Role.SUPER_ADMIN && organizationId.isEmpty()) {
            throw new IllegalArgumentException("Non super-admin principal must carry an organization");
        }
    }

    public boolean isSuperAdmin() {
        return role == Role.SUPER_ADMIN;
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    public boolean isAgent() {
        return role == Role.AGENT;
    }

    public boolean isService() {
        return role == Role.SERVICE;
    }

    /**
     * Venue-level check only. Organization ownership of the venue is enforced separately by the
     * org-scoped queries in each service.
     */
    public boolean canAccessVenue(UUID venueId) {
        return role != Role.AGENT || (venueId != null && venueIds.contains(venueId));
    }
}
