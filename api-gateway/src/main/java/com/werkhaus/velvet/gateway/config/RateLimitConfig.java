package com.werkhaus.velvet.gateway.config;

import java.net.InetSocketAddress;
import java.util.Optional;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.cloud.gateway.filter.ratelimit.RedisRateLimiter;
import org.springframework.cloud.gateway.support.ipresolver.RemoteAddressResolver;
import org.springframework.cloud.gateway.support.ipresolver.XForwardedRemoteAddressResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import reactor.core.publisher.Mono;

/**
 * Redis token-bucket limits for the unauthenticated public API. Keyed by client IP here; the
 * per-phone limit on reservation requests is added with the public booking endpoints (phase 4).
 * Credential endpoints (login, sign-up, refresh) have their own, stricter bucket.
 */
@Configuration
public class RateLimitConfig {

    @Bean
    @Primary
    RedisRateLimiter publicRateLimiter(GatewayProperties props) {
        return new RedisRateLimiter(props.publicRateLimit().replenishRate(), props.publicRateLimit().burstCapacity(), 1);
    }

    /** Login / sign-up / refresh: a human never needs more than a few per minute. */
    @Bean
    RedisRateLimiter authRateLimiter(GatewayProperties props) {
        return new RedisRateLimiter(props.authRateLimit().replenishRate(), props.authRateLimit().burstCapacity(), 1);
    }

    /**
     * Per phone on public booking requests: up to {@code burst} quickly, then one per minute
     * (1 token/s refill, each request costs 60 tokens).
     */
    @Bean
    RedisRateLimiter phoneRateLimiter(GatewayProperties props) {
        return new RedisRateLimiter(1, props.phoneRateLimit().burstCapacity() * 60, 60);
    }

    @Bean
    PhoneKeyResolver phoneKeyResolver(com.fasterxml.jackson.databind.ObjectMapper json) {
        return new PhoneKeyResolver(json);
    }

    @Bean
    @Primary
    KeyResolver clientIpKeyResolver(GatewayProperties props) {
        RemoteAddressResolver resolver = props.trustedProxies() > 0
                ? XForwardedRemoteAddressResolver.maxTrustedIndex(props.trustedProxies())
                : new RemoteAddressResolver() { };
        // Never return an empty key: the limiter would answer 403 to everyone it can't place.
        // Unplaceable clients share one "unknown" bucket instead.
        return exchange -> Mono.just(Optional.ofNullable(resolver.resolve(exchange))
                .map(InetSocketAddress::getAddress)
                .map(a -> "ip:" + a.getHostAddress())
                .orElse("ip:unknown"));
    }
}
