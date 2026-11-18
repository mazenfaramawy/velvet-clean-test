package com.werkhaus.velvet.gateway;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

/**
 * Gateway behaviour without any downstream service running: authentication is enforced before
 * routing, internal APIs are unreachable, and an unavailable service yields a clean 503.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"eureka.client.enabled=false", "spring.cloud.discovery.enabled=false",
                "management.health.redis.enabled=false"})
@AutoConfigureWebTestClient
class GatewayApplicationTest {

    @Autowired
    WebTestClient web;

    @MockitoBean
    ReactiveJwtDecoder jwtDecoder;

    @BeforeEach
    void validTokenDecodes() {
        Jwt jwt = Jwt.withTokenValue("valid")
                .header("alg", "RS256")
                .subject(UUID.randomUUID().toString())
                .claim("role", "ADMIN")
                .claim("org", UUID.randomUUID().toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(900))
                .build();
        given(jwtDecoder.decode(anyString())).willReturn(Mono.just(jwt));
    }

    @Test
    void staffApiWithoutTokenIs401InSharedFormat() {
        web.get().uri("/api/venues").exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().exists("X-Correlation-Id")
                .expectBody()
                .jsonPath("$.status").isEqualTo(401)
                .jsonPath("$.code").isEqualTo("UNAUTHORIZED")
                .jsonPath("$.errors").isMap()
                .jsonPath("$.timestamp").isNotEmpty();
    }

    @Test
    void internalApisAreNeverExposed() {
        web.get().uri("/internal/guests/find-or-create")
                .header(HttpHeaders.AUTHORIZATION, "Bearer valid")
                .exchange()
                .expectStatus().isForbidden()
                .expectBody().jsonPath("$.code").isEqualTo("FORBIDDEN");
    }

    @Test
    void routedServiceThatIsDownIs503() {
        web.get().uri("/api/venues")
                .header(HttpHeaders.AUTHORIZATION, "Bearer valid")
                .exchange()
                .expectStatus().isEqualTo(503)
                .expectBody().jsonPath("$.code").isEqualTo("SERVICE_UNAVAILABLE");
    }

    @Test
    void clientCorrelationIdIsKeptWhenSane() {
        web.get().uri("/actuator/health")
                .header("X-Correlation-Id", "trace-abc-12345")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals("X-Correlation-Id", "trace-abc-12345");
    }

    @Test
    void loginIsReachableWithoutATokenAndRoutedToIdentity() {
        // identity-service isn't running in this test: reaching "service unavailable" proves the
        // request passed security (no 401) and was routed.
        web.post().uri("/api/auth/login").exchange()
                .expectStatus().isEqualTo(503)
                .expectBody().jsonPath("$.code").isEqualTo("SERVICE_UNAVAILABLE");
    }

    @Test
    void credentialEndpointsUseTheStricterLimiter() {
        // Regression: with two limiter beans, @Primary once silently won for every route.
        web.post().uri("/api/auth/login").exchange()
                .expectHeader().valueEquals("X-RateLimit-Burst-Capacity", "10")
                .expectHeader().valueEquals("X-RateLimit-Replenish-Rate", "1");
        web.get().uri("/api/public/organizations/demo").exchange()
                .expectHeader().valueEquals("X-RateLimit-Burst-Capacity", "20")
                .expectHeader().valueEquals("X-RateLimit-Replenish-Rate", "5");
    }

    @Test
    void unknownPathIs404InSharedFormat() {
        web.get().uri("/api/nothing-here")
                .header(HttpHeaders.AUTHORIZATION, "Bearer valid")
                .exchange()
                .expectStatus().isNotFound()
                .expectBody().jsonPath("$.code").isEqualTo("NOT_FOUND");
    }
}
