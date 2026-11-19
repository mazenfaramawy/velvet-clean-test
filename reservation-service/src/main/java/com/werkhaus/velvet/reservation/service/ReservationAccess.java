package com.werkhaus.velvet.reservation.service;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.security.CurrentUser;
import com.werkhaus.velvet.reservation.domain.Reservation;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Loads a reservation for the signed-in staff member: it must belong to their organization (else
 * 404) and, for agents, to one of their venues (else 403).
 */
@Component
public class ReservationAccess {

    private final ReservationStore store;
    private final CurrentUser currentUser;

    public ReservationAccess(ReservationStore store, CurrentUser currentUser) {
        this.store = store;
        this.currentUser = currentUser;
    }

    public Reservation load(UUID reservationId) {
        Reservation r = store.load(currentUser.organizationId(), reservationId);
        if (!currentUser.principal().canAccessVenue(r.getVenueId())) {
            throw ApiException.forbidden("This reservation is at a venue you are not assigned to");
        }
        return r;
    }

    public UUID organizationId() {
        return currentUser.organizationId();
    }

    public UUID userId() {
        return currentUser.principal().userId();
    }

    public boolean isAdmin() {
        var p = currentUser.principal();
        return p.isAdmin() || p.isSuperAdmin();
    }
}
