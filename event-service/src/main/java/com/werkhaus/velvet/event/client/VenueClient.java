package com.werkhaus.velvet.event.client;

import java.util.List;
import java.util.UUID;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/** venue-service: the caller's token is forwarded, so an unassigned or foreign venue is refused there. */
@FeignClient(name = "venue-service", contextId = "eventVenueClient", primary = false)
public interface VenueClient {

    @GetMapping("/api/venues/{id}")
    Venue venue(@PathVariable("id") UUID id);

    /** Active tables (with their area), for giving event groups a table. */
    @GetMapping("/api/venues/{id}/tables")
    List<Table> tables(@PathVariable("id") UUID id);

    @GetMapping("/api/venues/{id}/areas")
    List<Area> areas(@PathVariable("id") UUID id);

    record Table(UUID id, UUID areaId, String label, int minSeats, int maxSeats, boolean active) {
    }

    record Area(UUID id, String name) {
    }

    record Policy(String timezone) {
    }

    record Venue(UUID id, String name, boolean active, Policy policy) {
    }
}
