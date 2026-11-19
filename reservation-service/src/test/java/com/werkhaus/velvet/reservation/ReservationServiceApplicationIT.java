package com.werkhaus.velvet.reservation;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Boots reservation-service against a real Postgres: migrations run, health is UP, the API is locked. */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"eureka.client.enabled=false", "velvet.seed.demo=true"})
class ReservationServiceApplicationIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    TestRestTemplate http;

    @Autowired
    ObjectMapper json;

    @Autowired
    com.werkhaus.velvet.reservation.repository.ReservationRepository reservations;

    @Test
    void demoSeedLoadsEveryStatusWithItsAuditTrail() {
        assertThat(reservations.count()).isGreaterThanOrEqualTo(30);
        assertThat(reservations.findAll().stream().map(r -> r.getStatus()).distinct())
                .hasSize(com.werkhaus.velvet.reservation.domain.ReservationStatus.values().length);
        assertThat(reservations.findByBookingCode("DEM0C0DE")).isPresent();
    }

    @Test
    void healthIsUp() throws Exception {
        ResponseEntity<String> res = http.getForEntity("/actuator/health", String.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(json.readTree(res.getBody()).path("status").asText()).isEqualTo("UP");
    }

    @Test
    void protectedEndpointsAnswer401InTheSharedErrorFormat() throws Exception {
        ResponseEntity<String> res = http.getForEntity("/api/anything", String.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        JsonNode body = json.readTree(res.getBody());
        assertThat(body.path("status").asInt()).isEqualTo(401);
        assertThat(body.path("code").asText()).isEqualTo("UNAUTHORIZED");
        assertThat(body.has("message")).isTrue();
        assertThat(body.has("errors")).isTrue();
        assertThat(body.has("timestamp")).isTrue();
    }

    @Test
    void responsesCarryACorrelationId() {
        ResponseEntity<String> res = http.getForEntity("/actuator/health", String.class);
        assertThat(res.getHeaders().getFirst("X-Correlation-Id")).isNotBlank();
    }
}
