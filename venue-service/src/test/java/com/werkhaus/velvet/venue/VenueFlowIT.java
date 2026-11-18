package com.werkhaus.velvet.venue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.testing.TestJwt;
import com.werkhaus.velvet.venue.client.IdentityClient;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** venue-service against real Postgres: setup rules, slot logic, scoping, isolation, public lookup. */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "eureka.client.enabled=false")
@Import(TestJwt.Config.class)
class VenueFlowIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    static final LocalDate TODAY = LocalDate.now(ZoneId.of("Africa/Cairo"));

    @Autowired
    TestRestTemplate http;

    @Autowired
    ObjectMapper json;

    @MockitoBean
    IdentityClient identity;

    final UUID orgA = UUID.randomUUID();
    final UUID orgB = UUID.randomUUID();
    String adminA;
    String adminB;

    @BeforeEach
    void setUp() {
        adminA = TestJwt.admin(orgA);
        adminB = TestJwt.admin(orgB);
        given(identity.organizationBySlug(anyString())).willThrow(new ApiException(
                com.werkhaus.velvet.common.error.ErrorCode.NOT_FOUND, "Organization not found"));
    }

    record Res(int status, JsonNode body) {
        String code() {
            return body.path("code").asText();
        }

        String id() {
            return body.path("id").asText();
        }
    }

    Res call(HttpMethod method, String path, String token, Object body) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            h.setBearerAuth(token);
        }
        ResponseEntity<String> r = http.exchange(path, method, new HttpEntity<>(body, h), String.class);
        try {
            return new Res(r.getStatusCode().value(), r.getBody() == null ? json.createObjectNode() : json.readTree(r.getBody()));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    String venue(String token, String slug) {
        Res r = call(HttpMethod.POST, "/api/venues", token, Map.of("name", "Venue " + slug, "slug", slug, "capacity", 60));
        assertThat(r.status()).as(r.body().toString()).isEqualTo(201);
        return r.id();
    }

    String area(String token, String venue, String name) {
        Res r = call(HttpMethod.POST, "/api/venues/" + venue + "/areas", token, Map.of("name", name, "type", "INDOOR"));
        assertThat(r.status()).isEqualTo(201);
        return r.id();
    }

    Res slot(String token, String venue, String name, List<String> days, String start, String end) {
        return call(HttpMethod.POST, "/api/venues/" + venue + "/slots", token,
                Map.of("name", name, "weekdays", days, "startTime", start, "endTime", end));
    }

    static final List<String> EVERY_DAY = List.of("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY");

    static String slug() {
        return "v-" + UUID.randomUUID().toString().substring(0, 8);
    }

    // ---------------------------------------------------------------------------------------

    @Test
    void anAdminSetsUpAVenueEndToEnd() {
        String v = venue(adminA, slug());
        String indoor = area(adminA, v, "Indoor");
        Res table = call(HttpMethod.POST, "/api/venues/" + v + "/tables", adminA,
                Map.of("areaId", indoor, "label", "T1", "minSeats", 2, "maxSeats", 4));
        assertThat(table.status()).isEqualTo(201);
        assertThat(slot(adminA, v, "Brunch", EVERY_DAY, "16:00", "19:00").status()).isEqualTo(201);
        assertThat(slot(adminA, v, "Slot 1", EVERY_DAY, "19:00", "22:00").status()).isEqualTo(201);
        Res late = slot(adminA, v, "Slot 2", EVERY_DAY, "22:00", "00:00");
        assertThat(late.status()).isEqualTo(201);
        assertThat(late.body().path("crossesMidnight").asBoolean()).isTrue();

        Res day = call(HttpMethod.GET, "/api/venues/" + v + "/schedule?date=" + TODAY, adminA, null);
        assertThat(day.body().path("slots").findValuesAsText("name")).containsExactly("Brunch", "Slot 1", "Slot 2");
        JsonNode slot2 = day.body().path("slots").get(2);
        assertThat(LocalDate.parse(slot2.path("endsAt").asText().substring(0, 10)))
                .as("22:00-00:00 ends on the next calendar day (UTC)").isAfterOrEqualTo(TODAY);
        assertThat(slot2.path("capacity").asInt()).isEqualTo(60);
    }

    @Test
    void tableRulesAreEnforced() {
        String v = venue(adminA, slug());
        String other = venue(adminA, slug());
        String area = area(adminA, v, "Main");
        String otherArea = area(adminA, other, "Main");

        Res minAboveMax = call(HttpMethod.POST, "/api/venues/" + v + "/tables", adminA,
                Map.of("areaId", area, "label", "X", "minSeats", 6, "maxSeats", 2));
        assertThat(minAboveMax.status()).isEqualTo(400);

        Res areaOfAnotherVenue = call(HttpMethod.POST, "/api/venues/" + v + "/tables", adminA,
                Map.of("areaId", otherArea, "label", "X", "minSeats", 2, "maxSeats", 2));
        assertThat(areaOfAnotherVenue.status()).isEqualTo(404);

        call(HttpMethod.POST, "/api/venues/" + v + "/tables", adminA, Map.of("areaId", area, "label", "T1", "minSeats", 1, "maxSeats", 2));
        Res dup = call(HttpMethod.POST, "/api/venues/" + v + "/tables", adminA, Map.of("areaId", area, "label", "t1", "minSeats", 1, "maxSeats", 2));
        assertThat(dup.status()).isEqualTo(409);

        Res archiveArea = call(HttpMethod.DELETE, "/api/venues/" + v + "/areas/" + area, adminA, null);
        assertThat(archiveArea.status()).as("area with active tables").isEqualTo(409);
    }

    @Test
    void venueSlugsAreUniquePerOrganizationOnly() {
        String s = slug();
        venue(adminA, s);
        assertThat(call(HttpMethod.POST, "/api/venues", adminA, Map.of("name", "Dup", "slug", s, "capacity", 10)).status())
                .isEqualTo(409);
        assertThat(call(HttpMethod.POST, "/api/venues", adminB, Map.of("name", "Same slug", "slug", s, "capacity", 10)).status())
                .as("another organization may use the same slug").isEqualTo(201);
    }

    @Test
    void overlappingSlotsAreRejectedIncludingAcrossMidnight() {
        String v = venue(adminA, slug());
        assertThat(slot(adminA, v, "Dinner", EVERY_DAY, "19:00", "22:00").status()).isEqualTo(201);
        Res overlap = slot(adminA, v, "Clash", EVERY_DAY, "21:00", "23:00");
        assertThat(overlap.status()).isEqualTo(409);
        assertThat(overlap.body().path("message").asText()).contains("Dinner");

        assertThat(slot(adminA, v, "Club", List.of("FRIDAY"), "22:00", "02:00").status()).isEqualTo(201);
        assertThat(slot(adminA, v, "After", List.of("SATURDAY"), "01:00", "03:00").status())
                .as("Friday's club night runs until 02:00 Saturday").isEqualTo(409);
        assertThat(slot(adminA, v, "Same time", List.of("SATURDAY"), "19:00", "19:00").status()).isEqualTo(400);
    }

    @Test
    void blackoutDatesCloseTheDay() {
        String v = venue(adminA, slug());
        slot(adminA, v, "Dinner", EVERY_DAY, "19:00", "22:00");
        LocalDate closed = TODAY.plusDays(3);
        assertThat(call(HttpMethod.POST, "/api/venues/" + v + "/blackout-dates", adminA,
                Map.of("date", closed.toString(), "reason", "Private event")).status()).isEqualTo(201);
        assertThat(call(HttpMethod.POST, "/api/venues/" + v + "/blackout-dates", adminA,
                Map.of("date", closed.toString())).status()).isEqualTo(409);

        Res day = call(HttpMethod.GET, "/api/venues/" + v + "/schedule?date=" + closed, adminA, null);
        assertThat(day.body().path("closed").asBoolean()).isTrue();
        assertThat(day.body().path("closedReason").asText()).isEqualTo("Private event");
        assertThat(day.body().path("slots").size()).isZero();
    }

    @Test
    void archivedSlotsAreNoLongerOffered() {
        String v = venue(adminA, slug());
        String id = slot(adminA, v, "Dinner", EVERY_DAY, "19:00", "22:00").id();
        assertThat(call(HttpMethod.DELETE, "/api/venues/" + v + "/slots/" + id, adminA, null).status()).isEqualTo(204);
        assertThat(call(HttpMethod.GET, "/api/venues/" + v + "/schedule?date=" + TODAY, adminA, null)
                .body().path("slots").size()).isZero();
        // and its time is free again
        assertThat(slot(adminA, v, "New dinner", EVERY_DAY, "19:00", "22:00").status()).isEqualTo(201);
    }

    @Test
    void agentsSeeOnlyTheirVenuesAndCannotChangeSetup() {
        String mine = venue(adminA, slug());
        String notMine = venue(adminA, slug());
        String agent = TestJwt.agent(orgA, UUID.fromString(mine));

        assertThat(call(HttpMethod.GET, "/api/venues", agent, null).body().findValuesAsText("id")).containsExactly(mine);
        assertThat(call(HttpMethod.GET, "/api/venues/" + mine + "/tables", agent, null).status()).isEqualTo(200);
        assertThat(call(HttpMethod.GET, "/api/venues/" + notMine, agent, null).status()).isEqualTo(403);
        assertThat(call(HttpMethod.GET, "/api/venues/" + notMine + "/slots", agent, null).status()).isEqualTo(403);
        assertThat(call(HttpMethod.POST, "/api/venues/" + mine + "/areas", agent,
                Map.of("name", "Bar", "type", "BAR")).status()).isEqualTo(403);
        assertThat(call(HttpMethod.PUT, "/api/venues/" + mine + "/policy", agent, Map.of("timezone", "Africa/Cairo",
                "capacity", 10, "bookingWindowDays", 30, "noShowGraceMinutes", 15, "autoConfirmHighCaliber", true))
                .status()).isEqualTo(403);
        assertThat(call(HttpMethod.POST, "/api/venues", agent, Map.of("name", "Agent venue", "slug", slug(), "capacity", 5)).status())
                .isEqualTo(403);
    }

    @Test
    void organizationsAreIsolated() {
        String a = venue(adminA, slug());
        area(adminA, a, "Indoor");

        assertThat(call(HttpMethod.GET, "/api/venues", adminB, null).body().findValuesAsText("id")).doesNotContain(a);
        assertThat(call(HttpMethod.GET, "/api/venues/" + a, adminB, null).status()).isEqualTo(404);
        assertThat(call(HttpMethod.GET, "/api/venues/" + a + "/areas", adminB, null).status()).isEqualTo(404);
        assertThat(call(HttpMethod.POST, "/api/venues/" + a + "/slots", adminB,
                Map.of("name", "Hijack", "weekdays", EVERY_DAY, "startTime", "10:00", "endTime", "11:00")).status()).isEqualTo(404);
        assertThat(call(HttpMethod.DELETE, "/api/venues/" + a, adminB, null).status()).isEqualTo(404);

        // the ownership check identity-service uses before assigning agents
        Res owned = call(HttpMethod.POST, "/internal/venues/ownership", adminB, Map.of("venueIds", List.of(a)));
        assertThat(owned.body().path("venueIds").size()).isZero();
        Res ownedA = call(HttpMethod.POST, "/internal/venues/ownership", adminA, Map.of("venueIds", List.of(a, UUID.randomUUID())));
        assertThat(ownedA.body().path("venueIds").findValuesAsText("")).isEmpty();
        assertThat(ownedA.body().path("venueIds").get(0).asText()).isEqualTo(a);
        assertThat(ownedA.body().path("venueIds").size()).isEqualTo(1);
    }

    @Test
    void superAdminWorksInsideTheChosenOrganization() {
        String a = venue(adminA, slug());
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(TestJwt.superAdmin());
        h.add("X-Organization-Id", orgA.toString());
        ResponseEntity<String> r = http.exchange("/api/venues/" + a, HttpMethod.GET, new HttpEntity<>(h), String.class);
        assertThat(r.getStatusCode().value()).isEqualTo(200);
    }

    @Test
    void publicBookingPageSeesSlotsInsideTheBookingWindowOnly() {
        String s = slug();
        String v = venue(adminA, s);
        slot(adminA, v, "Dinner", EVERY_DAY, "19:00", "22:00");
        given(identity.organizationBySlug(eq("group-a")))
                .willReturn(new IdentityClient.PublicOrganization(orgA, "Group A", "group-a", "Africa/Cairo"));

        Res venue = call(HttpMethod.GET, "/api/public/venues/group-a/" + s, null, null);
        assertThat(venue.status()).isEqualTo(200);
        assertThat(venue.body().path("organizationName").asText()).isEqualTo("Group A");
        assertThat(venue.body().path("lastBookableDate").asText()).isEqualTo(TODAY.plusDays(30).toString());
        assertThat(venue.body().has("capacity")).as("capacity is not public").isFalse();

        Res today = call(HttpMethod.GET, "/api/public/venues/group-a/" + s + "/slots?date=" + TODAY, null, null);
        assertThat(today.body().path("slots").findValuesAsText("name")).containsExactly("Dinner");
        assertThat(today.body().path("slots").get(0).has("capacity")).isFalse();

        Res past = call(HttpMethod.GET, "/api/public/venues/group-a/" + s + "/slots?date=" + TODAY.minusDays(1), null, null);
        assertThat(past.status()).isEqualTo(400);
        assertThat(past.code()).isEqualTo("BR-05");
        Res tooFar = call(HttpMethod.GET, "/api/public/venues/group-a/" + s + "/slots?date=" + TODAY.plusDays(31), null, null);
        assertThat(tooFar.code()).isEqualTo("BR-05");

        assertThat(call(HttpMethod.GET, "/api/public/venues/unknown-org/" + s, null, null).status()).isEqualTo(404);
        assertThat(call(HttpMethod.GET, "/api/public/venues/group-a/no-such-venue", null, null).status()).isEqualTo(404);
    }

    @Test
    void reservationServiceGetsAOneCallSnapshot() {
        String v = venue(adminA, slug());
        String area = area(adminA, v, "Indoor");
        call(HttpMethod.POST, "/api/venues/" + v + "/tables", adminA, Map.of("areaId", area, "label", "T1", "minSeats", 2, "maxSeats", 4));
        slot(adminA, v, "Dinner", EVERY_DAY, "19:00", "22:00");

        Res snap = call(HttpMethod.GET, "/internal/venues/" + v + "/snapshot?date=" + TODAY, adminA, null);
        assertThat(snap.status()).isEqualTo(200);
        assertThat(snap.body().path("capacity").asInt()).isEqualTo(60);
        assertThat(snap.body().path("noShowGraceMinutes").asInt()).isEqualTo(15);
        assertThat(snap.body().path("slots").findValuesAsText("name")).containsExactly("Dinner");
        assertThat(snap.body().path("tables").get(0).path("areaName").asText()).isEqualTo("Indoor");
        assertThat(call(HttpMethod.GET, "/internal/venues/" + v + "/snapshot?date=" + TODAY, adminB, null).status())
                .isEqualTo(404);
    }

    @Test
    void policyChangesApply() {
        String v = venue(adminA, slug());
        Map<String, Object> policy = new HashMap<>(Map.of("timezone", "Africa/Cairo", "capacity", 120,
                "bookingWindowDays", 60, "noShowGraceMinutes", 20, "autoConfirmHighCaliber", false));
        Res r = call(HttpMethod.PUT, "/api/venues/" + v + "/policy", adminA, policy);
        assertThat(r.status()).isEqualTo(200);
        assertThat(r.body().path("bookingWindowDays").asInt()).isEqualTo(60);
        policy.put("timezone", "Mars/Olympus");
        assertThat(call(HttpMethod.PUT, "/api/venues/" + v + "/policy", adminA, policy).status()).isEqualTo(400);
    }
}
