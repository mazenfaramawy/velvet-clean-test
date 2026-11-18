package com.werkhaus.velvet.identity.client;

import java.util.Set;
import java.util.UUID;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/** venue-service, by Eureka name. The caller's token is forwarded, so answers are org-scoped. */
@FeignClient(name = "venue-service", contextId = "identityVenueClient", path = "/internal/venues")
public interface VenueClient {

    /** Which of these venue IDs belong to the caller's organization. */
    @PostMapping("/ownership")
    Ownership ownership(@RequestBody Ownership request);

    record Ownership(Set<UUID> venueIds) {
    }
}
