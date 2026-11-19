package com.werkhaus.velvet.event.client;

import java.util.UUID;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/** venue-service: the caller's token is forwarded, so an unassigned or foreign venue is refused there. */
@FeignClient(name = "venue-service", contextId = "eventVenueClient", primary = false)
public interface VenueClient {

    @GetMapping("/api/venues/{id}")
    Venue venue(@PathVariable("id") UUID id);

    record Policy(String timezone) {
    }

    record Venue(UUID id, String name, boolean active, Policy policy) {
    }
}
