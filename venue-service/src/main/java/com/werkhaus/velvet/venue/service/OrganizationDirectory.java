package com.werkhaus.velvet.venue.service;

import com.werkhaus.velvet.venue.client.IdentityClient;
import com.werkhaus.velvet.venue.client.IdentityClient.PublicOrganization;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

/**
 * Organization slug → organization, for the public booking page. Cached briefly (see
 * spring.cache.caffeine.spec) so a busy booking page doesn't call identity-service on every view;
 * a suspended organization stops resolving within that window. Misses (404) are not cached.
 */
@Component
public class OrganizationDirectory {

    private final IdentityClient identity;

    public OrganizationDirectory(IdentityClient identity) {
        this.identity = identity;
    }

    @Cacheable(cacheNames = "organizationsBySlug")
    public PublicOrganization bySlug(String slug) {
        return identity.organizationBySlug(slug);
    }
}
