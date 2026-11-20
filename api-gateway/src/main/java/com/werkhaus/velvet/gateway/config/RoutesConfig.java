package com.werkhaus.velvet.gateway.config;

import java.util.List;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.cloud.gateway.filter.ratelimit.RedisRateLimiter;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Which service owns which path. Order matters: the more specific /api/venues/{id}/… paths owned
 * by reservation- and event-service are matched before venue-service's catch-all /api/venues/**.
 * <p>
 * {@code /internal/**} (service-to-service only) is never routed; security denies it before routing.
 */
@Configuration
public class RoutesConfig {

    public static final String IDENTITY = "identity-service";
    public static final String VENUE = "venue-service";
    public static final String GUEST = "guest-service";
    public static final String RESERVATION = "reservation-service";
    public static final String EVENT = "event-service";
    public static final List<String> SERVICES = List.of(IDENTITY, VENUE, GUEST, RESERVATION, EVENT);

    @Bean
    RouteLocator velvetRoutes(RouteLocatorBuilder builder,
                              // explicit qualifiers: with two limiters, @Primary would otherwise win for both
                              @Qualifier("publicRateLimiter") RedisRateLimiter publicRateLimiter,
                              @Qualifier("authRateLimiter") RedisRateLimiter authRateLimiter,
                              @Qualifier("phoneRateLimiter") RedisRateLimiter phoneRateLimiter,
                              KeyResolver clientIpKeyResolver,
                              PhoneKeyResolver phoneKeyResolver) {
        RouteLocatorBuilder.Builder routes = builder.routes()
                // ---- public (guest-facing, no login, rate limited) ----------------------------
                // booking requests: limited per IP *and* per phone (body cached to read the phone)
                .route("public-reservation-requests", r -> r.order(0)
                        .path("/api/public/venues/*/*/reservation-requests")
                        .filters(f -> f
                                .cacheRequestBody(String.class)
                                .requestRateLimiter(c -> c.setRateLimiter(publicRateLimiter).setKeyResolver(clientIpKeyResolver))
                                .requestRateLimiter(c -> c.setRateLimiter(phoneRateLimiter).setKeyResolver(phoneKeyResolver)))
                        .uri(lb(RESERVATION)))
                .route("public-reservations", r -> r.order(0)
                        .path("/api/public/venues/*/*/availability",
                                "/api/public/reservations/**")
                        .filters(f -> f.requestRateLimiter(c -> c
                                .setRateLimiter(publicRateLimiter)
                                .setKeyResolver(clientIpKeyResolver)))
                        .uri(lb(RESERVATION)))
                // event requests: the same per-IP + per-phone limits as table requests
                .route("public-event-requests", r -> r.order(0)
                        .path("/api/public/events/*/requests")
                        .filters(f -> f
                                .cacheRequestBody(String.class)
                                .requestRateLimiter(c -> c.setRateLimiter(publicRateLimiter).setKeyResolver(clientIpKeyResolver))
                                .requestRateLimiter(c -> c.setRateLimiter(phoneRateLimiter).setKeyResolver(phoneKeyResolver)))
                        .uri(lb(EVENT)))
                .route("public-events", r -> r.order(0)
                        .path("/api/public/events/**", "/api/public/passes/**")
                        .filters(f -> f.requestRateLimiter(c -> c
                                .setRateLimiter(publicRateLimiter)
                                .setKeyResolver(clientIpKeyResolver)))
                        .uri(lb(EVENT)))
                .route("public-organizations", r -> r.order(0)
                        .path("/api/public/organizations/**")
                        .filters(f -> f.requestRateLimiter(c -> c
                                .setRateLimiter(publicRateLimiter)
                                .setKeyResolver(clientIpKeyResolver)))
                        .uri(lb(IDENTITY)))
                .route("public-venues", r -> r.order(1)
                        .path("/api/public/venues/**")
                        .filters(f -> f.requestRateLimiter(c -> c
                                .setRateLimiter(publicRateLimiter)
                                .setKeyResolver(clientIpKeyResolver)))
                        .uri(lb(VENUE)))

                // ---- identity ---------------------------------------------------------------
                // Credential endpoints get a tighter per-IP limit (password guessing, sign-up spam).
                .route("identity-credentials", r -> r.order(9)
                        .path("/api/auth/login", "/api/auth/signup", "/api/auth/refresh")
                        .filters(f -> f.requestRateLimiter(c -> c
                                .setRateLimiter(authRateLimiter)
                                .setKeyResolver(clientIpKeyResolver)))
                        .uri(lb(IDENTITY)))
                .route("identity", r -> r.order(10)
                        .path("/api/auth/**", "/api/organizations/**", "/api/organization/**",
                                "/api/staff/**", "/api/invite-codes/**", "/.well-known/**")
                        .uri(lb(IDENTITY)))

                // ---- venue-scoped paths owned by other services (before /api/venues/**) ------
                .route("venue-reservations", r -> r.order(10)
                        .path("/api/venues/*/reservations/**", "/api/venues/*/reservations",
                                "/api/venues/*/walk-ins", "/api/venues/*/availability", "/api/venues/*/requests",
                                "/api/venues/*/dashboard", "/api/venues/*/message-templates/**",
                                "/api/venues/*/message-templates")
                        .uri(lb(RESERVATION)))
                .route("venue-events", r -> r.order(10)
                        .path("/api/venues/*/events/**", "/api/venues/*/events")
                        .uri(lb(EVENT)))
                .route("guest-reservations", r -> r.order(10)
                        .path("/api/guests/*/reservations")
                        .uri(lb(RESERVATION)))

                // ---- service-owned roots ----------------------------------------------------
                .route("reservations", r -> r.order(20)
                        .path("/api/reservations/**", "/api/message-templates/**")
                        .uri(lb(RESERVATION)))
                .route("events", r -> r.order(20)
                        .path("/api/events/**", "/api/passes/**", "/api/event-requests/**", "/api/ticket-types/**", "/api/passcodes/**")
                        .uri(lb(EVENT)))
                .route("guests", r -> r.order(20)
                        .path("/api/guests/**", "/api/guest-categories/**", "/api/guest-tags/**")
                        .uri(lb(GUEST)))
                .route("venues", r -> r.order(30)
                        .path("/api/venues/**")
                        .uri(lb(VENUE)));

        // ---- per-service health and OpenAPI docs (aggregated Swagger UI at /swagger-ui.html) --
        for (String service : SERVICES) {
            routes.route("health-" + service, r -> r.order(5)
                    .path("/health/" + service)
                    .filters(f -> f.setPath("/actuator/health"))
                    .uri(lb(service)));
            routes.route("docs-" + service, r -> r.order(5)
                    .path("/docs/" + service + "/v3/api-docs")
                    .filters(f -> f.setPath("/v3/api-docs"))
                    .uri(lb(service)));
        }
        return routes.build();
    }

    private static String lb(String service) {
        return "lb://" + service;
    }
}
