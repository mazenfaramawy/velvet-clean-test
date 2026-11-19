package com.werkhaus.velvet.gateway.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code velvet.gateway.*}
 *
 * @param corsAllowedOrigins  browser origins allowed to call the API (the Next.js app)
 * @param trustedProxies      number of proxies in front of the gateway whose X-Forwarded-For
 *                            entries we trust for the client IP; 0 = use the socket address
 * @param publicRateLimit     token bucket per client IP for /api/public/**
 * @param authRateLimit       token bucket per client IP for login / sign-up / refresh
 * @param phoneRateLimit      booking requests per phone: burstCapacity quickly, then one per minute
 * @param jwkSetUri           identity-service JWKS used to validate access tokens
 */
@ConfigurationProperties("velvet.gateway")
public record GatewayProperties(
        List<String> corsAllowedOrigins,
        int trustedProxies,
        RateLimit publicRateLimit,
        RateLimit authRateLimit,
        RateLimit phoneRateLimit,
        String jwkSetUri) {

    public GatewayProperties {
        corsAllowedOrigins = corsAllowedOrigins == null ? List.of("http://localhost:3000") : corsAllowedOrigins;
        publicRateLimit = publicRateLimit == null ? new RateLimit(5, 20) : publicRateLimit;
        authRateLimit = authRateLimit == null ? new RateLimit(1, 10) : authRateLimit;
        phoneRateLimit = phoneRateLimit == null ? new RateLimit(1, 5) : phoneRateLimit;
        jwkSetUri = jwkSetUri == null ? "http://identity-service:8081/.well-known/jwks.json" : jwkSetUri;
    }

    /** @param replenishRate tokens added per second; @param burstCapacity bucket size */
    public record RateLimit(int replenishRate, int burstCapacity) {
    }
}
