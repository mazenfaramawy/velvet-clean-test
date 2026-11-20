package com.werkhaus.velvet.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.werkhaus.velvet.common.testing.TestJwt;
import com.werkhaus.velvet.event.support.Fakes;
import com.werkhaus.velvet.event.support.MutableClock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** event-service on real Postgres: events, passes, BR-11 check-in, concurrency, isolation. */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "eureka.client.enabled=false")
@Import({TestJwt.Config.class, Fakes.class})
class EventFlowIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired TestRestTemplate http;
    @Autowired ObjectMapper json;
    @Autowired MutableClock clock;
    @Autowired Fakes.FakeVenues venues;
    @Autowired Fakes.FakeGuests guests;

    UUID org;
    UUID venue;
    String admin;
    String agent;
    int seq;

    @BeforeEach
    void setUp() {
        clock.set(Fakes.NOW);
        org = UUID.randomUUID();
        venue = venues.add(org);
        admin = TestJwt.admin(org);
        agent = TestJwt.agent(org, venue);
    }

    record Res(int status, JsonNode body) {
        String code() {
            return body.path("code").asText();
        }

        String id() {
            return body.path("id").asText();
        }
    }

    Res call(HttpMethod m, String path, String token, Object body) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        h.setBearerAuth(token);
        ResponseEntity<String> r = http.exchange(path, m, new HttpEntity<>(body, h), String.class);
        try {
            return new Res(r.getStatusCode().value(), r.getBody() == null || !r.getBody().startsWith("{") && !r.getBody().startsWith("[")
                    ? json.createObjectNode() : json.readTree(r.getBody()));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    String event(int capacity) {
        Res r = call(HttpMethod.POST, "/api/venues/" + venue + "/events", admin, Map.of("name", "Nile Sessions",
                "date", "2026-11-20", "startTime", "22:00", "endTime", "02:00", "capacity", capacity));
        assertThat(r.status()).as(r.body().toString()).isEqualTo(201);
        return r.id();
    }

    Res issue(String event, String token, int admits) {
        Map<String, Object> body = new HashMap<>(Map.of("fullName", "Guest " + (++seq), "phone", String.format("0100%07d", seq), "admits", admits));
        return call(HttpMethod.POST, "/api/events/" + event + "/passes", token, body);
    }

    Res scan(String value) {
        return call(HttpMethod.POST, "/api/passes/check-in", agent, Map.of("scanned", value));
    }

    @Test
    void anEventRunsPastMidnightInTheVenueZone() {
        Res r = call(HttpMethod.GET, "/api/events/" + event(50), agent, null);
        assertThat(r.body().path("startsAt").asText()).isEqualTo("2026-11-20T20:00:00Z");
        assertThat(r.body().path("endsAt").asText()).isEqualTo("2026-11-21T00:00:00Z");
    }

    @Test
    void onlyAdminsCreateEventsAgentsIssueAndScan() {
        assertThat(call(HttpMethod.POST, "/api/venues/" + venue + "/events", agent, Map.of("name", "Agent party",
                "date", "2026-11-20", "startTime", "22:00", "endTime", "23:00", "capacity", 5)).status()).isEqualTo(403);
        String e = event(50);
        Res pass = issue(e, agent, 2);
        assertThat(pass.status()).isEqualTo(201);
        assertThat(pass.body().path("code").asText()).matches("^[0-9A-HJKMNP-TV-Z]{8}$");
        assertThat(pass.body().path("qrPayload").asText()).startsWith("VELVET-PASS:");
    }

    @Test
    void aPassAdmitsOnce_br11() {
        String e = event(50);
        Res pass = issue(e, agent, 2);
        Res first = scan(pass.body().path("qrPayload").asText());
        assertThat(first.status()).isEqualTo(200);
        assertThat(first.body().path("admits").asInt()).isEqualTo(2);

        Res again = scan(pass.body().path("qrPayload").asText());
        assertThat(again.status()).isEqualTo(409);
        assertThat(again.code()).isEqualTo("BR-11");
        assertThat(again.body().path("message").asText()).isEqualTo("Everyone on this pass is already in (first in at 20:00)");
        assertThat(scan(pass.body().path("code").asText().toLowerCase()).code()).as("typed code, same pass").isEqualTo("BR-11");
    }

    @Test
    void aPassOnlyWorksOnItsDate_br11() {
        String e = event(50);
        String code = issue(e, agent, 1).body().path("code").asText();
        clock.set(Instant.parse("2026-11-19T18:00:00Z")); // Thursday
        Res early = scan(code);
        assertThat(early.code()).isEqualTo("BR-11");
        assertThat(early.body().path("message").asText()).contains("Friday 20 November");
        clock.set(Instant.parse("2026-11-20T23:30:00Z")); // 01:30 Saturday, event still on
        assertThat(scan(code).status()).isEqualTo(200);
    }

    @Test
    void revokedPassesAndCancelledEventsDoNotAdmit() {
        String e = event(50);
        Res p1 = issue(e, agent, 1);
        assertThat(call(HttpMethod.DELETE, "/api/passes/" + p1.id(), agent, null).status()).isEqualTo(204);
        assertThat(scan(p1.body().path("code").asText()).body().path("message").asText()).contains("revoked");

        Res p2 = issue(e, agent, 1);
        assertThat(call(HttpMethod.POST, "/api/events/" + e + "/cancel", admin, null).status()).isEqualTo(200);
        assertThat(scan(p2.body().path("code").asText()).body().path("message").asText()).contains("cancelled");
        assertThat(issue(e, agent, 1).status()).isEqualTo(409);
    }

    @Test
    void capacityAndOnePassPerGuest() {
        String e = event(5);
        assertThat(issue(e, agent, 3).status()).isEqualTo(201);
        Res full = issue(e, agent, 3);
        assertThat(full.status()).isEqualTo(409);
        assertThat(full.body().path("message").asText()).contains("Only 2 places left");
        Map<String, Object> dup = Map.of("fullName", "Dup", "phone", "01009999999");
        assertThat(call(HttpMethod.POST, "/api/events/" + e + "/passes", agent, dup).status()).isEqualTo(201);
        assertThat(call(HttpMethod.POST, "/api/events/" + e + "/passes", agent, dup).status()).isEqualTo(409);
    }

    @Test
    void blacklistedGuestsGetNoPass() {
        String e = event(50);
        guests.blacklisted.add("+201005555555");
        Res r = call(HttpMethod.POST, "/api/events/" + e + "/passes", agent, Map.of("fullName", "Banned", "phone", "01005555555"));
        assertThat(r.status()).isEqualTo(403);
        assertThat(r.code()).isEqualTo("BR-06");
    }

    @Test
    void tenSimultaneousScansAdmitExactlyOnce() throws Exception {
        String payload = issue(event(50), agent, 1).body().path("qrPayload").asText();
        CountDownLatch go = new CountDownLatch(1);
        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            tasks.add(() -> {
                go.await();
                return scan(payload).status();
            });
        }
        List<Integer> results = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(10)) {
            List<Future<Integer>> futures = tasks.stream().map(pool::submit).toList();
            go.countDown();
            for (Future<Integer> f : futures) {
                results.add(f.get());
            }
        }
        assertThat(results.stream().filter(s -> s == 200).count()).isEqualTo(1);
        assertThat(results.stream().filter(s -> s == 409).count()).isEqualTo(9);
    }

    @Test
    void qrCodeIsAnSvg() {
        Res pass = issue(event(50), agent, 1);
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(agent);
        ResponseEntity<String> r = http.exchange("/api/passes/" + pass.id() + "/qr.svg", HttpMethod.GET, new HttpEntity<>(h), String.class);
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        assertThat(r.getBody()).startsWith("<svg").contains("<path");
    }

    @Test
    void organizationsAndVenuesAreIsolated() {
        String e = event(50);
        Res pass = issue(e, agent, 1);
        String otherAdmin = TestJwt.admin(UUID.randomUUID());
        assertThat(call(HttpMethod.GET, "/api/events/" + e, otherAdmin, null).status()).isEqualTo(404);
        assertThat(call(HttpMethod.GET, "/api/events/" + e + "/passes", otherAdmin, null).status()).isEqualTo(404);
        assertThat(call(HttpMethod.POST, "/api/passes/check-in", otherAdmin, Map.of("scanned", pass.body().path("qrPayload").asText()))
                .status()).as("another org's pass does not exist").isEqualTo(404);
        String agentElsewhere = TestJwt.agent(org, UUID.randomUUID());
        assertThat(call(HttpMethod.GET, "/api/events/" + e, agentElsewhere, null).status()).isEqualTo(403);
        assertThat(call(HttpMethod.POST, "/api/passes/check-in", agentElsewhere, Map.of("scanned", pass.body().path("code").asText()))
                .status()).isEqualTo(403);
    }
}
