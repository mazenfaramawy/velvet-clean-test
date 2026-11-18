package com.werkhaus.velvet.guest.client;

import java.util.UUID;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/** identity-service by Eureka name; the caller's token is forwarded. */
@FeignClient(name = "identity-service", contextId = "guestIdentityClient")
public interface IdentityClient {

    @GetMapping("/internal/organizations/{id}")
    OrganizationSettings organization(@PathVariable("id") UUID id);

    record OrganizationSettings(UUID id, String name, String timezone, int noShowBlacklistThreshold) {
    }
}
