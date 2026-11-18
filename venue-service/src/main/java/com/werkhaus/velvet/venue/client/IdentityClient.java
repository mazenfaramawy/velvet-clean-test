package com.werkhaus.velvet.venue.client;

import java.util.UUID;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/** identity-service, by Eureka name. Only its public organization lookup is used here. */
@FeignClient(name = "identity-service", contextId = "venueIdentityClient")
public interface IdentityClient {

    @GetMapping("/api/public/organizations/{slug}")
    PublicOrganization organizationBySlug(@PathVariable("slug") String slug);

    record PublicOrganization(UUID id, String name, String slug, String timezone) {
    }
}
