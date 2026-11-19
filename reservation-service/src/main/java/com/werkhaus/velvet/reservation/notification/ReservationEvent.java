package com.werkhaus.velvet.reservation.notification;

import java.util.UUID;

/**
 * Something the guest should hear about. Published inside the transaction that caused it and
 * delivered only after commit, so a guest is never told about a booking that rolled back.
 *
 * @param subject/body set only for CANCELLED_BY_VENUE (the admin-written template, already rendered)
 */
public record ReservationEvent(Kind kind, UUID reservationId, String subject, String body) {

    public enum Kind {
        REQUEST_RECEIVED, CONFIRMED, DECLINED, CANCELLED_BY_GUEST, CANCELLED_BY_VENUE, REMINDER
    }

    public static ReservationEvent of(Kind kind, UUID reservationId) {
        return new ReservationEvent(kind, reservationId, null, null);
    }
}
