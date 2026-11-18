package com.werkhaus.velvet.guest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.testing.TestJwt;
import com.werkhaus.velvet.guest.client.IdentityClient;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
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

/** guest-service against real Postgres: BR-12 matching, labels, blacklist, BR-09, isolation. */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "eureka.client.enabled=false")
@Import(TestJwt.Config.class)
class GuestFlowIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    TestRestTemplate http;

    @Autowired
    ObjectMapper json;

    @MockitoBean
    IdentityClient identity;

    UUID orgA;
    UUID orgB;
    String adminA;
    String agentA;
    String adminB;

    @BeforeEach
    void setUp() {
        orgA = UUID.randomUUID();
        orgB = UUID.randomUUID();
        adminA = TestJwt.admin(orgA);
        agentA = TestJwt.agent(orgA);
        adminB = TestJwt.admin(orgB);
        given(identity.organization(any())).willAnswer(inv ->
                new IdentityClient.OrganizationSettings(inv.getArgument(0), "Org", "Africa/Cairo", 3));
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
        h.setBearerAuth(token);
        ResponseEntity<String> r = http.exchange(path, method, new HttpEntity<>(body, h), String.class);
        try {
            return new Res(r.getStatusCode().value(), r.getBody() == null ? json.createObjectNode() : json.readTree(r.getBody()));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    Res match(String token, UUID org, String name, String phone, String email) {
        Map<String, Object> body = new HashMap<>(Map.of("organizationId", org, "fullName", name, "phone", phone));
        if (email != null) {
            body.put("email", email);
        }
        return call(HttpMethod.POST, "/internal/guests/find-or-create", token, body);
    }

    String newGuest(String token, String name, String phone) {
        Res r = call(HttpMethod.POST, "/api/guests", token, Map.of("fullName", name, "phone", phone));
        assertThat(r.status()).as(r.body().toString()).isEqualTo(201);
        return r.id();
    }

    Res count(String token, String guestId, UUID reservation, String kind) {
        return call(HttpMethod.POST, "/internal/guests/" + guestId + "/counter-events", token,
                Map.of("reservationId", reservation, "kind", kind));
    }

    // ---------------------------------------------------------------------------------------

    @Test
    void theSamePhoneInAnyFormatIsTheSameGuest() {
        Res first = match(adminA, orgA, "Laila Mansour", "0100 111 2233", null);
        assertThat(first.status()).isEqualTo(200);
        assertThat(first.body().path("created").asBoolean()).isTrue();
        assertThat(first.body().path("guest").path("phone").asText()).isEqualTo("+201001112233");

        Res again = match(adminA, orgA, "Laila M.", "+20 100 111 2233", "laila@example.com");
        assertThat(again.body().path("created").asBoolean()).isFalse();
        assertThat(again.body().path("guest").path("id").asText()).isEqualTo(first.body().path("guest").path("id").asText());
        assertThat(again.body().path("guest").path("fullName").asText()).as("name is not overwritten").isEqualTo("Laila Mansour");
        assertThat(again.body().path("guest").path("email").asText()).as("missing email is filled").isEqualTo("laila@example.com");
    }

    @Test
    void organizationsHaveSeparateProfilesForTheSamePhone() {
        String a = match(adminA, orgA, "Same Person", "01009998877", null).body().path("guest").path("id").asText();
        String b = match(adminB, orgB, "Same Person", "01009998877", null).body().path("guest").path("id").asText();
        assertThat(a).isNotEqualTo(b);
    }

    @Test
    void simultaneousFirstBookingsFromOnePhoneCreateOneProfile() throws Exception {
        Callable<String> book = () -> match(adminA, orgA, "Racer", "01007770000", null).body().path("guest").path("id").asText();
        try (var pool = Executors.newFixedThreadPool(8)) {
            var futures = pool.invokeAll(java.util.Collections.nCopies(8, book));
            java.util.Set<String> ids = new java.util.HashSet<>();
            for (var f : futures) {
                ids.add(f.get());
            }
            assertThat(ids).hasSize(1);
        }
    }

    @Test
    void invalidPhonesAreRejectedWithBr12() {
        Res r = call(HttpMethod.POST, "/api/guests", agentA, Map.of("fullName", "Someone", "phone", "12345"));
        assertThat(r.status()).isEqualTo(400);
        assertThat(r.code()).isEqualTo("BR-12");
        assertThat(match(adminA, orgA, "X Y", "abc", null).code()).isEqualTo("BR-12");
    }

    @Test
    void creatingAKnownPhonePointsToTheExistingProfile() {
        String id = newGuest(agentA, "Omar Khaled", "01002223344");
        Res dup = call(HttpMethod.POST, "/api/guests", agentA, Map.of("fullName", "Omar K", "phone", "+201002223344"));
        assertThat(dup.status()).isEqualTo(409);
        assertThat(dup.body().path("errors").path("guestId").asText()).isEqualTo(id);
    }

    @Test
    void agentsCreateAndAttachLabelsAndEveryoneCanFilterByThem() {
        String hana = newGuest(agentA, "Hana Youssef", "01003334455");
        newGuest(agentA, "Karim Nabil", "01006667788");
        Res tag = call(HttpMethod.POST, "/api/guest-tags", agentA, Map.of("name", "Nut allergy", "color", "#B3261E"));
        assertThat(tag.status()).isEqualTo(201);
        assertThat(call(HttpMethod.POST, "/api/guest-tags", agentA, Map.of("name", "nut ALLERGY")).status()).isEqualTo(409);

        Res tagged = call(HttpMethod.PUT, "/api/guests/" + hana + "/tags/" + tag.id(), agentA, null);
        assertThat(tagged.body().path("tags").findValuesAsText("name")).containsExactly("Nut allergy");

        Res filtered = call(HttpMethod.GET, "/api/guests?tagId=" + tag.id(), adminA, null);
        assertThat(filtered.body().path("items").findValuesAsText("fullName")).containsExactly("Hana Youssef");

        // only admins rename or delete labels
        assertThat(call(HttpMethod.DELETE, "/api/guest-tags/" + tag.id(), agentA, null).status()).isEqualTo(403);
        assertThat(call(HttpMethod.DELETE, "/api/guest-tags/" + tag.id(), adminA, null).status()).isEqualTo(204);
        assertThat(call(HttpMethod.GET, "/api/guests/" + hana, agentA, null).body().path("tags").size()).isZero();
    }

    @Test
    void searchByNameOrPhone() {
        newGuest(adminA, "Yasmin Fawzy", "01005556677");
        newGuest(adminA, "Tarek Fahmy", "01110001122");
        assertThat(call(HttpMethod.GET, "/api/guests?q=yasm", agentA, null).body().path("items").findValuesAsText("fullName"))
                .containsExactly("Yasmin Fawzy");
        assertThat(call(HttpMethod.GET, "/api/guests?q=0111 000", agentA, null).body().path("items").findValuesAsText("fullName"))
                .containsExactly("Tarek Fahmy");
    }

    @Test
    void onlyAdminsBlacklistAndEveryChangeIsAudited() {
        String id = newGuest(agentA, "Ahmed Samy", "01008889900");
        assertThat(call(HttpMethod.POST, "/api/guests/" + id + "/blacklist", agentA, Map.of("reason", "Abusive")).status())
                .isEqualTo(403);

        Res black = call(HttpMethod.POST, "/api/guests/" + id + "/blacklist", adminA, Map.of("reason", "Abusive to staff"));
        assertThat(black.status()).isEqualTo(200);
        assertThat(black.body().path("blacklisted").asBoolean()).isTrue();
        assertThat(black.body().path("blacklist").path("automatic").asBoolean()).isFalse();
        assertThat(call(HttpMethod.GET, "/api/guests?blacklisted=true", agentA, null).body().path("items")
                .findValuesAsText("id")).contains(id);

        assertThat(call(HttpMethod.DELETE, "/api/guests/" + id + "/blacklist", adminA, Map.of("reason", "Apologized")).status())
                .isEqualTo(200);
        Res audit = call(HttpMethod.GET, "/api/guests/" + id + "/audit", agentA, null);
        assertThat(audit.body().findValuesAsText("to")).containsExactly("BLACKLISTED", "ALLOWED");
        assertThat(audit.body().findValuesAsText("actorType")).containsOnly("STAFF");
    }

    @Test
    void highCaliberCategoryShowsOnTheBookingSummary() {
        Res vip = call(HttpMethod.POST, "/api/guest-categories", adminA, Map.of("name", "VIP", "highCaliber", true));
        assertThat(call(HttpMethod.POST, "/api/guest-categories", agentA, Map.of("name", "Nope", "highCaliber", false)).status())
                .isEqualTo(403);
        String id = newGuest(agentA, "Rana Abdelaziz", "01113334455");
        call(HttpMethod.PUT, "/api/guests/" + id + "/category", agentA, Map.of("categoryId", vip.id()));
        Res summary = call(HttpMethod.GET, "/internal/guests/" + id, adminA, null);
        assertThat(summary.body().path("highCaliber").asBoolean()).isTrue();
        assertThat(summary.body().path("categoryName").asText()).isEqualTo("VIP");
    }

    @Test
    void notesBelongToTheirAuthor() {
        String id = newGuest(agentA, "Dina Saleh", "01111112233");
        Res note = call(HttpMethod.POST, "/api/guests/" + id + "/notes", agentA, Map.of("body", "Celebrating 10 years"));
        assertThat(note.status()).isEqualTo(201);
        String otherAgent = TestJwt.agent(orgA);
        assertThat(call(HttpMethod.DELETE, "/api/guests/" + id + "/notes/" + note.id(), otherAgent, null).status()).isEqualTo(403);
        assertThat(call(HttpMethod.DELETE, "/api/guests/" + id + "/notes/" + note.id(), adminA, null).status()).isEqualTo(204);
    }

    @Test
    void visitsAndNoShowsCountOncePerReservation() {
        String id = newGuest(adminA, "Mostafa Ibrahim", "01004445566");
        UUID reservation = UUID.randomUUID();
        assertThat(count(adminA, id, reservation, "VISIT").body().path("counted").asBoolean()).isTrue();
        Res retry = count(adminA, id, reservation, "VISIT");
        assertThat(retry.body().path("counted").asBoolean()).isFalse();
        assertThat(retry.body().path("guest").path("visitCount").asInt()).isEqualTo(1);
    }

    @Test
    void thirdNoShowBlacklistsAutomatically_br09() {
        String id = newGuest(adminA, "Hazem Salah", "01201112233");
        assertThat(count(adminA, id, UUID.randomUUID(), "NO_SHOW").body().path("autoBlacklisted").asBoolean()).isFalse();
        assertThat(count(adminA, id, UUID.randomUUID(), "NO_SHOW").body().path("autoBlacklisted").asBoolean()).isFalse();
        Res third = count(adminA, id, UUID.randomUUID(), "NO_SHOW");
        assertThat(third.body().path("autoBlacklisted").asBoolean()).isTrue();
        assertThat(third.body().path("guest").path("blacklisted").asBoolean()).isTrue();
        assertThat(third.body().path("guest").path("noShowCount").asInt()).isEqualTo(3);

        Res profile = call(HttpMethod.GET, "/api/guests/" + id, adminA, null);
        assertThat(profile.body().path("blacklist").path("automatic").asBoolean()).isTrue();
        assertThat(profile.body().path("blacklist").path("reason").asText()).contains("BR-09");
        assertThat(call(HttpMethod.GET, "/api/guests/" + id + "/audit", adminA, null).body().findValuesAsText("actorType"))
                .containsExactly("SYSTEM");
    }

    @Test
    void thresholdIsPerOrganization() {
        given(identity.organization(orgA)).willReturn(new IdentityClient.OrganizationSettings(orgA, "A", "Africa/Cairo", 5));
        String id = newGuest(adminA, "Malak Hesham", "01205556677");
        for (int i = 0; i < 4; i++) {
            assertThat(count(adminA, id, UUID.randomUUID(), "NO_SHOW").body().path("autoBlacklisted").asBoolean()).isFalse();
        }
        assertThat(count(adminA, id, UUID.randomUUID(), "NO_SHOW").body().path("autoBlacklisted").asBoolean()).isTrue();
    }

    @Test
    void identityDownMeansTheNoShowIsNotCounted() {
        String id = newGuest(adminA, "Youssef Hamdy", "01114445566");
        given(identity.organization(any())).willThrow(ApiException.serviceUnavailable("identity-service", null));
        Res r = count(adminA, id, UUID.randomUUID(), "NO_SHOW");
        assertThat(r.status()).isEqualTo(503);
        assertThat(call(HttpMethod.GET, "/api/guests/" + id, adminA, null).body().path("noShowCount").asInt()).isZero();
    }

    @Test
    void organizationsAreIsolated() {
        String id = newGuest(adminA, "Private Guest", "01207778899");
        assertThat(call(HttpMethod.GET, "/api/guests/" + id, adminB, null).status()).isEqualTo(404);
        assertThat(call(HttpMethod.PATCH, "/api/guests/" + id, adminB, Map.of("fullName", "Hacked")).status()).isEqualTo(404);
        assertThat(call(HttpMethod.POST, "/api/guests/" + id + "/blacklist", adminB, Map.of("reason", "x")).status()).isEqualTo(404);
        assertThat(call(HttpMethod.GET, "/api/guests?q=Private", adminB, null).body().path("items").size()).isZero();
        assertThat(count(adminB, id, UUID.randomUUID(), "NO_SHOW").status()).isEqualTo(404);
        // a service can't create guests in another organization by naming it in the body
        assertThat(match(adminB, orgA, "Sneaky", "01000000001", null).status()).isEqualTo(403);
        assertThat(call(HttpMethod.GET, "/api/guests/" + id, adminA, null).body().path("fullName").asText())
                .isEqualTo("Private Guest");
    }

    @Test
    void guestsAreStaffOnly() {
        HttpHeaders h = new HttpHeaders();
        assertThat(http.exchange("/api/guests", HttpMethod.GET, new HttpEntity<>(h), String.class).getStatusCode().value())
                .isEqualTo(401);
        assertThat(List.of(adminA)).isNotEmpty();
    }
}
