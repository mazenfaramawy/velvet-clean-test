package com.werkhaus.velvet.reservation.client;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

/** venue-service by Eureka name. */
@FeignClient(name = "venue-service", contextId = "reservationVenueClient", primary = false)
public interface VenueClient {

    /** Public lookup by slugs (no token needed): gives venue and organization IDs. */
    @GetMapping("/api/public/venues/{orgSlug}/{venueSlug}")
    PublicVenue publicVenue(@PathVariable("orgSlug") String orgSlug, @PathVariable("venueSlug") String venueSlug);

    /** Policy, slots running on the date and bookable tables, scoped to the caller's organization. */
    @GetMapping("/internal/venues/{venueId}/snapshot")
    Snapshot snapshot(@PathVariable("venueId") UUID venueId,
                      @RequestParam("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date);

    record PublicVenue(UUID id, UUID organizationId, String organizationName, String name, String slug,
                       String timezone, LocalDate today, LocalDate lastBookableDate) {
    }

    record Slot(UUID id, String name,
                @JsonFormat(pattern = "HH:mm") LocalTime startTime,
                @JsonFormat(pattern = "HH:mm") LocalTime endTime,
                Instant startsAt, Instant endsAt, int capacity) {
    }

    record Table(UUID id, UUID areaId, String areaName, String label, int minSeats, int maxSeats) {
        public boolean fits(int partySize) {
            return partySize >= minSeats && partySize <= maxSeats;
        }
    }

    record Snapshot(UUID venueId, UUID organizationId, String name, String timezone, int capacity,
                    int bookingWindowDays, int noShowGraceMinutes, boolean autoConfirmHighCaliber,
                    LocalDate date, LocalDate today, boolean closed, String closedReason,
                    List<Slot> slots, List<Table> tables) {

        public Optional<Slot> slot(UUID slotId) {
            return slots.stream().filter(s -> s.id().equals(slotId)).findFirst();
        }

        public Optional<Table> table(UUID tableId) {
            return tables.stream().filter(t -> t.id().equals(tableId)).findFirst();
        }
    }
}
