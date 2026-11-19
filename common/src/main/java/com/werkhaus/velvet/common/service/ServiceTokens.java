package com.werkhaus.velvet.common.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.web.client.RestClient;

/**
 * Obtains (and caches until shortly before expiry) a service token per organization from
 * identity-service. Used when a service must call another one with no staff member involved,
 * e.g. while handling a guest's public booking.
 * <p>
 * Uses a plain load-balanced {@link RestClient}, not Feign, so fetching a token never triggers the
 * Feign interceptor that attaches tokens.
 */
public class ServiceTokens {

    private final RestClient identity;
    private final String clientId;
    private final String clientSecret;
    private final Clock clock;
    private final Map<UUID, Token> cache = new ConcurrentHashMap<>();

    public ServiceTokens(RestClient identity, String clientId, String clientSecret, Clock clock) {
        this.identity = identity;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.clock = clock;
    }

    record Request(String clientId, String clientSecret, UUID organizationId) {
    }

    record Token(String accessToken, Instant expiresAt) {
    }

    public String forOrganization(UUID organizationId) {
        Token cached = cache.get(organizationId);
        if (cached != null && clock.instant().isBefore(cached.expiresAt().minusSeconds(30))) {
            return cached.accessToken();
        }
        Token fresh = identity.post()
                .uri("/internal/service-tokens")
                .body(new Request(clientId, clientSecret, organizationId))
                .retrieve()
                .body(Token.class);
        cache.put(organizationId, fresh);
        return fresh.accessToken();
    }
}
