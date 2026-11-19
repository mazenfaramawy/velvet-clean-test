package com.werkhaus.velvet.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.werkhaus.velvet.common.demo.DemoIds;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import com.werkhaus.velvet.identity.client.VenueClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * identity-service end to end against a real Postgres: organizations, invite sign-up, approval,
 * login (BR-14), refresh rotation and reuse detection, tenant isolation, SUPER_ADMIN reach.
 */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "eureka.client.enabled=false",
        "velvet.identity.jwt.generate-if-missing=true",
        "velvet.identity.cookie.secure=false",
        "velvet.identity.seed.demo=true",
        "velvet.identity.seed.super-admin-email=" + IdentityFlowIT.SUPER_EMAIL,
        "velvet.identity.seed.super-admin-password=" + IdentityFlowIT.PASSWORD,
        "velvet.identity.seed.demo-password=" + IdentityFlowIT.PASSWORD,
        "velvet.identity.service-clients.reservation-service=" + IdentityFlowIT.SERVICE_SECRET
})
class IdentityFlowIT {

    static final String SUPER_EMAIL = "ops@werkhaus.test";
    static final String PASSWORD = "Correct-Horse-42";
    static final String SERVICE_SECRET = "service-secret-for-tests";

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void keys(DynamicPropertyRegistry registry) throws Exception {
        Path dir = Files.createTempDirectory("velvet-keys");
        registry.add("velvet.identity.jwt.key-dir", dir::toString);
    }

    @Autowired
    TestRestTemplate http;

    /** venue-service is not running here: by default every requested venue "belongs" to the org. */
    @MockitoBean
    VenueClient venueClient;

    @BeforeEach
    void venuesBelongToTheCaller() {
        given(venueClient.ownership(any())).willAnswer(inv -> inv.getArgument(0));
    }

    @Autowired
    ObjectMapper json;

    // ------------------------------------------------------------------ helpers

    record Res(int status, JsonNode body, HttpHeaders headers) {
        String code() {
            return body.path("code").asText();
        }
    }

    Res call(HttpMethod method, String path, String token, Object body, Map<String, String> headers) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            h.setBearerAuth(token);
        }
        headers.forEach(h::add);
        ResponseEntity<String> r = http.exchange(path, method, new HttpEntity<>(body, h), String.class);
        try {
            JsonNode node = r.getBody() == null ? json.createObjectNode() : json.readTree(r.getBody());
            return new Res(r.getStatusCode().value(), node, r.getHeaders());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    Res call(HttpMethod method, String path, String token, Object body) {
        return call(method, path, token, body, Map.of());
    }

    Res login(String email, String password) {
        return call(HttpMethod.POST, "/api/auth/login", null, Map.of("email", email, "password", password));
    }

    String token(String email) {
        Res r = login(email, PASSWORD);
        assertThat(r.status()).as("login %s: %s", email, r.body()).isEqualTo(200);
        return r.body().path("accessToken").asText();
    }

    static String refreshCookie(Res r) {
        return r.headers().get(HttpHeaders.SET_COOKIE).stream()
                .filter(c -> c.startsWith("velvet_refresh="))
                .map(c -> c.substring("velvet_refresh=".length(), c.indexOf(';')))
                .findFirst().orElseThrow();
    }

    Res refresh(String cookie) {
        return call(HttpMethod.POST, "/api/auth/refresh", null, null, Map.of(HttpHeaders.COOKIE, "velvet_refresh=" + cookie));
    }

    /** A brand-new organization with its own admin; returns {orgId, adminToken}. */
    String[] newOrganization() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String adminEmail = "admin-" + suffix + "@org.test";
        Res created = call(HttpMethod.POST, "/api/organizations", token(SUPER_EMAIL), Map.of(
                "name", "Group " + suffix,
                "slug", "group-" + suffix,
                "admin", Map.of("fullName", "Admin " + suffix, "email", adminEmail, "password", PASSWORD)));
        assertThat(created.status()).as(created.body().toString()).isEqualTo(201);
        return new String[] {created.body().path("organization").path("id").asText(), token(adminEmail)};
    }

    String newInvite(String adminToken, Integer maxUses) {
        Map<String, Object> body = maxUses == null ? Map.of() : Map.of("maxUses", maxUses);
        Res r = call(HttpMethod.POST, "/api/invite-codes", adminToken, body);
        assertThat(r.status()).isEqualTo(201);
        return r.body().path("code").asText();
    }

    Res signup(String invite, String email) {
        return call(HttpMethod.POST, "/api/auth/signup", null, Map.of(
                "inviteCode", invite, "fullName", "New Agent", "email", email, "password", PASSWORD));
    }

    // ------------------------------------------------------------------ tests

    @Test
    void superAdminCreatesOrganizationWhoseAdminCanSignInImmediately() {
        String[] org = newOrganization();
        Res me = call(HttpMethod.GET, "/api/auth/me", org[1], null);
        assertThat(me.status()).isEqualTo(200);
        assertThat(me.body().path("role").asText()).isEqualTo("ADMIN");
        assertThat(me.body().path("organizationId").asText()).isEqualTo(org[0]);
    }

    @Test
    void inviteSignupIsPendingUntilApprovedWithVenues() {
        String[] org = newOrganization();
        String email = "agent-" + UUID.randomUUID() + "@org.test";

        Res signed = signup(newInvite(org[1], null), email);
        assertThat(signed.status()).isEqualTo(201);
        assertThat(signed.body().path("status").asText()).isEqualTo("PENDING");
        String agentId = signed.body().path("id").asText();

        // BR-14: pending staff cannot log in
        Res blocked = login(email, PASSWORD);
        assertThat(blocked.status()).isEqualTo(403);
        assertThat(blocked.code()).isEqualTo("BR-14");

        // approving an agent requires at least one venue
        Res noVenues = call(HttpMethod.POST, "/api/staff/" + agentId + "/approve", org[1], Map.of("venueIds", List.of()));
        assertThat(noVenues.status()).isEqualTo(400);
        assertThat(noVenues.body().path("errors").has("venueIds")).isTrue();

        UUID venue = UUID.randomUUID();
        Res approved = call(HttpMethod.POST, "/api/staff/" + agentId + "/approve", org[1], Map.of("venueIds", List.of(venue)));
        assertThat(approved.status()).isEqualTo(200);
        assertThat(approved.body().path("status").asText()).isEqualTo("ACTIVE");

        // approving twice is a conflict
        assertThat(call(HttpMethod.POST, "/api/staff/" + agentId + "/approve", org[1],
                Map.of("venueIds", List.of(venue))).status()).isEqualTo(409);

        // now the agent can sign in, and the token carries org + venues
        Res login = login(email, PASSWORD);
        assertThat(login.status()).isEqualTo(200);
        Jwt jwt = decodeWithJwks(login.body().path("accessToken").asText());
        assertThat(jwt.getClaimAsString("role")).isEqualTo("AGENT");
        assertThat(jwt.getClaimAsString("org")).isEqualTo(org[0]);
        assertThat(jwt.getClaimAsStringList("venues")).containsExactly(venue.toString());

        // the approval is in the audit trail, attributed to the admin
        Res audit = call(HttpMethod.GET, "/api/staff/" + agentId + "/audit", org[1], null);
        assertThat(audit.body().findValuesAsText("to")).containsSubsequence("PENDING", "ACTIVE");
    }

    @Test
    void wrongPasswordAndUnknownEmailLookTheSame() {
        Res wrong = login(SUPER_EMAIL, "not-the-password");
        Res unknown = login("nobody@nowhere.test", "whatever-password");
        assertThat(wrong.status()).isEqualTo(401);
        assertThat(unknown.status()).isEqualTo(401);
        assertThat(wrong.code()).isEqualTo("INVALID_CREDENTIALS").isEqualTo(unknown.code());
    }

    @Test
    void refreshRotatesAndAReusedTokenEndsTheWholeSession() {
        Res login = login(SUPER_EMAIL, PASSWORD);
        String first = refreshCookie(login);
        assertThat(login.headers().getFirst(HttpHeaders.SET_COOKIE)).contains("HttpOnly").contains("Path=/api/auth");

        Res r1 = refresh(first);
        assertThat(r1.status()).isEqualTo(200);
        String second = refreshCookie(r1);
        assertThat(second).isNotEqualTo(first);

        // replaying the first (already rotated) token = theft signal → family revoked
        Res replay = refresh(first);
        assertThat(replay.status()).isEqualTo(401);
        assertThat(replay.code()).isEqualTo("INVALID_REFRESH_TOKEN");
        // ...including the legitimate latest token
        assertThat(refresh(second).status()).isEqualTo(401);
    }

    @Test
    void logoutRevokesTheRefreshToken() {
        String cookie = refreshCookie(login(SUPER_EMAIL, PASSWORD));
        Res out = call(HttpMethod.POST, "/api/auth/logout", null, null, Map.of(HttpHeaders.COOKIE, "velvet_refresh=" + cookie));
        assertThat(out.status()).isEqualTo(204);
        assertThat(refresh(cookie).status()).isEqualTo(401);
    }

    @Test
    void deactivatedStaffCannotSignInOrRefresh() {
        String[] org = newOrganization();
        String email = "leaver-" + UUID.randomUUID() + "@org.test";
        String id = signup(newInvite(org[1], null), email).body().path("id").asText();
        call(HttpMethod.POST, "/api/staff/" + id + "/approve", org[1], Map.of("venueIds", List.of(UUID.randomUUID())));
        String cookie = refreshCookie(login(email, PASSWORD));

        assertThat(call(HttpMethod.POST, "/api/staff/" + id + "/deactivate", org[1], Map.of("reason", "left")).status())
                .isEqualTo(200);

        assertThat(login(email, PASSWORD).code()).isEqualTo("ACCOUNT_DEACTIVATED");
        assertThat(refresh(cookie).status()).isEqualTo(401);
    }

    @Test
    void singleUseInviteCannotBeUsedTwice() {
        String[] org = newOrganization();
        String invite = newInvite(org[1], 1);
        assertThat(signup(invite, "first-" + UUID.randomUUID() + "@org.test").status()).isEqualTo(201);
        Res second = signup(invite, "second-" + UUID.randomUUID() + "@org.test");
        assertThat(second.status()).isEqualTo(400);
        assertThat(second.code()).isEqualTo("INVALID_INVITE_CODE");
    }

    @Test
    void duplicateEmailIsAConflict() {
        String[] org = newOrganization();
        String invite = newInvite(org[1], null);
        String email = "dup-" + UUID.randomUUID() + "@org.test";
        assertThat(signup(invite, email).status()).isEqualTo(201);
        assertThat(signup(invite, email.toUpperCase()).status()).isEqualTo(409);
    }

    @Test
    void suspendedOrganizationCannotSignIn() {
        String[] org = newOrganization();
        String adminEmail = call(HttpMethod.GET, "/api/auth/me", org[1], null).body().path("email").asText();
        Res suspended = call(HttpMethod.PATCH, "/api/organizations/" + org[0], token(SUPER_EMAIL), Map.of("status", "SUSPENDED"));
        assertThat(suspended.status()).isEqualTo(200);
        assertThat(login(adminEmail, PASSWORD).code()).isEqualTo("ORGANIZATION_SUSPENDED");
    }

    @Test
    void demoSeedHasAPendingAgentWhoIsBlockedByBr14() {
        assertThat(login("youssef@demo.velvet.test", PASSWORD).code()).isEqualTo("BR-14");
        Jwt nour = decodeWithJwks(token("nour@demo.velvet.test"));
        assertThat(nour.getClaimAsStringList("venues"))
                .containsExactlyInAnyOrder(DemoIds.VENUE_LUNE.toString(), DemoIds.VENUE_CEDAR.toString());
    }

    @Nested
    class TenantIsolation {

        @Test
        void anAdminCannotSeeOrTouchAnotherOrganizationsStaff() {
            String[] a = newOrganization();
            String[] b = newOrganization();
            String pendingInA = signup(newInvite(a[1], null), "a-" + UUID.randomUUID() + "@org.test").body().path("id").asText();
            String inviteInA = call(HttpMethod.GET, "/api/invite-codes", a[1], null).body().get(0).path("id").asText();

            // B's list never contains A's people
            Res listB = call(HttpMethod.GET, "/api/staff", b[1], null);
            assertThat(listB.body().path("items").findValuesAsText("id")).doesNotContain(pendingInA);

            // A's records are invisible to B: 404, not 403 (no probing for IDs)
            assertThat(call(HttpMethod.GET, "/api/staff/" + pendingInA, b[1], null).status()).isEqualTo(404);
            assertThat(call(HttpMethod.POST, "/api/staff/" + pendingInA + "/approve", b[1],
                    Map.of("venueIds", List.of(UUID.randomUUID()))).status()).isEqualTo(404);
            assertThat(call(HttpMethod.DELETE, "/api/staff/" + pendingInA, b[1], null).status()).isEqualTo(404);
            assertThat(call(HttpMethod.DELETE, "/api/invite-codes/" + inviteInA, b[1], null).status()).isEqualTo(404);
            assertThat(call(HttpMethod.GET, "/api/staff/" + pendingInA + "/audit", b[1], null).status()).isEqualTo(404);

            // ...and an admin cannot reach another org through the super-admin header
            Res spoof = call(HttpMethod.GET, "/api/staff", b[1], null, Map.of("X-Organization-Id", a[0]));
            assertThat(spoof.body().path("items").findValuesAsText("id")).doesNotContain(pendingInA);

            // still pending in A: B's attempts changed nothing
            assertThat(call(HttpMethod.GET, "/api/staff/" + pendingInA, a[1], null).body().path("status").asText())
                    .isEqualTo("PENDING");
        }

        @Test
        void agentsCannotUseAdminEndpoints() {
            String agent = token("karim@demo.velvet.test");
            assertThat(call(HttpMethod.GET, "/api/staff", agent, null).status()).isEqualTo(403);
            assertThat(call(HttpMethod.POST, "/api/invite-codes", agent, Map.of()).status()).isEqualTo(403);
            assertThat(call(HttpMethod.PATCH, "/api/organization/settings", agent,
                    Map.of("noShowBlacklistThreshold", 5)).status()).isEqualTo(403);
            assertThat(call(HttpMethod.GET, "/api/organizations", agent, null).status()).isEqualTo(403);
        }

        @Test
        void adminsCannotManageOrganizations() {
            String admin = token("admin@demo.velvet.test");
            assertThat(call(HttpMethod.GET, "/api/organizations", admin, null).status()).isEqualTo(403);
        }

        @Test
        void superAdminActsInsideAChosenOrganizationAndIsAudited() {
            String[] a = newOrganization();
            String pending = signup(newInvite(a[1], null), "sa-" + UUID.randomUUID() + "@org.test").body().path("id").asText();
            String sa = token(SUPER_EMAIL);

            // without choosing an organization: 400
            Res noOrg = call(HttpMethod.GET, "/api/staff", sa, null);
            assertThat(noOrg.status()).isEqualTo(400);
            assertThat(noOrg.body().path("errors").has("X-Organization-Id")).isTrue();

            Map<String, String> inA = Map.of("X-Organization-Id", a[0]);
            assertThat(call(HttpMethod.GET, "/api/staff", sa, null, inA).body().path("items").findValuesAsText("id"))
                    .contains(pending);
            Res approved = call(HttpMethod.POST, "/api/staff/" + pending + "/approve", sa,
                    Map.of("venueIds", List.of(UUID.randomUUID())), inA);
            assertThat(approved.status()).isEqualTo(200);

            Res audit = call(HttpMethod.GET, "/api/staff/" + pending + "/audit", a[1], null);
            assertThat(audit.body().findValuesAsText("actorType")).contains("SUPER_ADMIN");
        }
    }

    @Test
    void venuesOfAnotherOrganizationCannotBeAssigned() {
        String[] org = newOrganization();
        String id = signup(newInvite(org[1], null), "v-" + UUID.randomUUID() + "@org.test").body().path("id").asText();
        given(venueClient.ownership(any())).willReturn(new VenueClient.Ownership(java.util.Set.of()));
        Res r = call(HttpMethod.POST, "/api/staff/" + id + "/approve", org[1], Map.of("venueIds", List.of(UUID.randomUUID())));
        assertThat(r.status()).isEqualTo(400);
        assertThat(r.body().path("errors").has("venueIds")).isTrue();
        assertThat(call(HttpMethod.GET, "/api/staff/" + id, org[1], null).body().path("status").asText()).isEqualTo("PENDING");
    }

    @Test
    void venueServiceDownMeansNothingIsSaved() {
        String[] org = newOrganization();
        String id = signup(newInvite(org[1], null), "d-" + UUID.randomUUID() + "@org.test").body().path("id").asText();
        given(venueClient.ownership(any())).willThrow(
                com.werkhaus.velvet.common.error.ApiException.serviceUnavailable("venue-service", null));
        Res r = call(HttpMethod.POST, "/api/staff/" + id + "/approve", org[1], Map.of("venueIds", List.of(UUID.randomUUID())));
        assertThat(r.status()).isEqualTo(503);
        assertThat(call(HttpMethod.GET, "/api/staff/" + id, org[1], null).body().path("status").asText()).isEqualTo("PENDING");
    }

    @Test
    void tenWrongPasswordsLockTheAccountEvenForTheRightOne() {
        String[] org = newOrganization();
        String email = call(HttpMethod.GET, "/api/auth/me", org[1], null).body().path("email").asText();
        for (int i = 1; i <= 9; i++) {
            assertThat(login(email, "wrong-password-" + i).code()).isEqualTo("INVALID_CREDENTIALS");
        }
        Res tenth = login(email, "wrong-password-10");
        assertThat(tenth.status()).isEqualTo(429);
        assertThat(tenth.code()).isEqualTo("ACCOUNT_LOCKED");
        assertThat(login(email, PASSWORD).code()).as("locked even with the right password").isEqualTo("ACCOUNT_LOCKED");
    }

    @Test
    void servicesGetShortLivedTokensThatOnlyOpenInternalEndpoints() {
        String org = DemoIds.ORGANIZATION.toString();
        Res wrong = call(HttpMethod.POST, "/internal/service-tokens", null,
                Map.of("clientId", "reservation-service", "clientSecret", "guess", "organizationId", org));
        assertThat(wrong.status()).isEqualTo(401);
        Res unknown = call(HttpMethod.POST, "/internal/service-tokens", null,
                Map.of("clientId", "event-service", "clientSecret", "", "organizationId", org));
        assertThat(unknown.status()).as("clients without a configured secret are refused").isIn(400, 401);

        Res ok = call(HttpMethod.POST, "/internal/service-tokens", null,
                Map.of("clientId", "reservation-service", "clientSecret", SERVICE_SECRET, "organizationId", org));
        assertThat(ok.status()).isEqualTo(200);
        String token = ok.body().path("accessToken").asText();
        Jwt jwt = decodeWithJwks(token);
        assertThat(jwt.getClaimAsString("role")).isEqualTo("SERVICE");
        assertThat(jwt.getClaimAsString("org")).isEqualTo(org);
        assertThat(jwt.getExpiresAt()).isBefore(java.time.Instant.now().plusSeconds(301));

        assertThat(call(HttpMethod.GET, "/internal/organizations/" + org, token, null).status()).isEqualTo(200);
        assertThat(call(HttpMethod.GET, "/api/staff", token, null, Map.of("X-Organization-Id", org)).status()).isEqualTo(403);
        assertThat(call(HttpMethod.GET, "/api/auth/me", token, null).status()).isEqualTo(403);
    }

    @Test
    void publicOrganizationLookupExposesOnlyPublicFields() {
        Res r = call(HttpMethod.GET, "/api/public/organizations/demo-hospitality", null, null);
        assertThat(r.status()).isEqualTo(200);
        assertThat(r.body().path("name").asText()).isEqualTo("Demo Hospitality Group");
        assertThat(r.body().has("noShowBlacklistThreshold")).isFalse();
        assertThat(call(HttpMethod.GET, "/api/public/organizations/does-not-exist", null, null).status()).isEqualTo(404);
    }

    @Test
    void validationErrorsUseTheSharedFormat() {
        Res r = call(HttpMethod.POST, "/api/auth/signup", null, Map.of("inviteCode", "", "email", "not-an-email",
                "fullName", "X", "password", "short"));
        assertThat(r.status()).isEqualTo(400);
        assertThat(r.code()).isEqualTo("VALIDATION_FAILED");
        assertThat(r.body().path("errors").has("email")).isTrue();
        assertThat(r.body().path("errors").has("password")).isTrue();
    }

    private Jwt decodeWithJwks(String token) {
        try {
            String jwks = http.getForObject("/.well-known/jwks.json", String.class);
            RSAKey key = JWKSet.parse(jwks).getKeys().get(0).toRSAKey();
            return NimbusJwtDecoder.withPublicKey(key.toRSAPublicKey()).build().decode(token);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
