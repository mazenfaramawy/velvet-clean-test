package com.werkhaus.velvet.reservation.domain;

public enum ReservationSource {
    /** The guest's own request from the public booking page. */
    PUBLIC,
    /** Entered by staff from a phone call or DM; confirmed immediately. */
    DIRECT,
    /** Seated at the door, arrived immediately. */
    WALK_IN
}
