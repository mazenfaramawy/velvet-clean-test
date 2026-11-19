package com.werkhaus.velvet.reservation.notification;

import java.util.UUID;

/** A message for one guest, already rendered, independent of the channel that will carry it. */
public record Notification(UUID organizationId, UUID reservationId, ReservationEvent.Kind kind,
                           String guestName, String phone, String email, String subject, String body) {
}
