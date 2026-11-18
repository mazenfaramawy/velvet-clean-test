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
 */
@Configuration
public class RateLimitConfig {

    @Bean
    @Primary
    RedisRateLimiter publicRateLimiter(GatewayProperties props) {
        return new RedisRateLimiter(props.publicRateLimit().replenishRate(), props.publicRateLimit().burstCapacity(), 1);
    }

    @Bean
    @Primary
    KeyResolver clientIpKeyResolver(GatewayProperties props) {
        RemoteAddressResolver resolver = props.trustedProxies() > 0
                ? XForwardedRemoteAddressResolver.maxTrustedIndex(props.trustedProxies())
                : new RemoteAddressResolver() { };
        return exchange -> Mono.justOrEmpty(Optional.ofNullable(resolver.resolve(exchange))
                .map(InetSocketAddress::getAddress)
                .map(a -> "ip:" + a.getHostAddress()));
    }
}
