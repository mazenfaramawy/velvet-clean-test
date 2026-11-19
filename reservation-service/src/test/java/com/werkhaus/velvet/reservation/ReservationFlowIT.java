package com.werkhaus.velvet.reservation;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.werkhaus.velvet.common.testing.TestJwt;
import com.werkhaus.velvet.reservation.client.VenueClient;
import com.werkhaus.velvet.reservation.repository.ReservationRepository;
import com.werkhaus.velvet.reservation.repository.SlotCapacityRepository;
import com.werkhaus.velvet.reservation.support.FakeGuests;
import com.werkhaus.velvet.reservation.support.FakeVenues;
import com.werkhaus.velvet.reservation.support.MutableClock;
import com.werkhaus.velvet.reservation.support.ReservationTestConfig;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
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
import org.junit.jupiter.api.Nested;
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

/**
 * reservation-service end to end on real Postgres: every business rule through the HTTP API, the
 * state machine, audit, concurrency (BR-02 row lock, BR-03 unique index), downstream outages and
 * tenant isolation. venue-service and guest-service are in-memory fakes with the same contract.
 */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "eureka.client.enabled=false",
        "velvet.notifications.reminder-interval=PT1H"})
@Import({TestJwt.Config.class, ReservationTestConfig.class})
class ReservationFlowIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired TestRestTemplate http;
    @Autowired ObjectMapper json;
    @Autowired MutableClock clock;
    @Autowired FakeVenues venues;
    @Autowired FakeGuests guests;
    @Autowired ReservationRepository reservations;
    @Autowired SlotCapacityRepository capacities;

    UUID org;
    String orgSlug;
    FakeVenues.Venue venue;
    FakeVenues.SlotDef brunch;
    FakeVenues.SlotDef dinner;
    FakeVenues.SlotDef late;
    VenueClient.Table t2;
    VenueClient.Table t4;
    VenueClient.Table t4b;
    VenueClient.Table t8;
    String admin;
    String agent;
    LocalDate today;
    int phoneSeq;

    @BeforeEach
    void setUp() {
        clock.set(ReservationTestConfig.START); // 14:00 Cairo
        venues.down = false;
        guests.down = false;
        org = UUID.randomUUID();
        orgSlug = "org-" + org.toString().substring(0, 8);
        venue = venues.add(org, orgSlug, "lune");
        brunch = venue.slot("Brunch", "16:00", "19:00", 20);
        dinner = venue.slot("Slot 1", "19:00", "22:00", 20);
        late = venue.slot("Slot 2", "22:00", "02:00", 20);
        t2 = venue.table("T2", 1, 2);
        t4 = venue.table("T4", 2, 4);
        t4b = venue.table("T4B", 2, 4);
        t8 = venue.table("T8", 4, 8);
        admin = TestJwt.admin(org);
        agent = TestJwt.agent(org, venue.id);
        today = venues.today();
    }

    // ------------------------------------------------------------------------------- helpers

    record Res(int status, JsonNode body) {
        String code() {
            return body.path("code").asText();
        }

        String id() {
            return body.path("id").asText();
        }

        String status_() {
            return body.path("status").asText();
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

    String phone() {
        return String.format("0100%07d", ++phoneSeq + (int) (Math.abs(org.getLeastSignificantBits()) % 9_000_000));
    }

    Res publicRequest(FakeVenues.SlotDef slot, LocalDate date, int party, String phone) {
        Map<String, Object> body = new HashMap<>(Map.of("date", date.toString(), "slotId", slot.id(), "partySize", party,
                "fullName", "Guest " + phone, "phone", phone));
        return call(HttpMethod.POST, "/api/public/venues/" + orgSlug + "/lune/reservation-requests", null, body);
    }

    Res direct(String token, FakeVenues.SlotDef slot, int party, UUID tableId, String phone) {
        Map<String, Object> body = new HashMap<>(Map.of("date", today.toString(), "slotId", slot.id(), "partySize", party,
                "fullName", "Direct " + phone, "phone", phone));
        if (tableId != null) {
            body.put("tableId", tableId);
        }
        return call(HttpMethod.POST, "/api/venues/" + venue.id + "/reservations", token, body);
    }

    String idByCode(String code) {
        return reservations.findByBookingCode(code).orElseThrow().getId().toString();
    }

    Res action(String token, String id, String action, Object body) {
        return call(HttpMethod.POST, "/api/reservations/" + id + "/" + action, token, body);
    }

    JsonNode counters(FakeVenues.SlotDef slot) {
        return call(HttpMethod.GET, "/api/venues/" + venue.id + "/dashboard?date=" + today + "&slotId=" + slot.id(), admin, null)
                .body().path("counters");
    }

    // ------------------------------------------------------------------------------- public flow

    @Test
    void publicRequestIsPendingHoldsCoversAndGetsAnUnguessableCode() {
        Res r = publicRequest(dinner, today, 4, phone());
        assertThat(r.status()).isEqualTo(201);
        assertThat(r.status_()).isEqualTo("PENDING");
        assertThat(r.body().path("bookingCode").asText()).matches("^[0-9A-HJKMNP-TV-Z]{8}$");
        assertThat(r.body().has("id")).as("no internal ids on public responses").isFalse();

        JsonNode c = counters(dinner);
        assertThat(c.path("coversPending").asInt()).isEqualTo(4);
        assertThat(c.path("coversBooked").asInt()).isEqualTo(4);
        assertThat(c.path("pendingRequests").asInt()).isEqualTo(1);

        String id = idByCode(r.body().path("bookingCode").asText());
        Res audit = call(HttpMethod.GET, "/api/reservations/" + id + "/audit", agent, null);
        assertThat(audit.body().get(0).path("actorType").asText()).isEqualTo("PUBLIC");
        assertThat(audit.body().get(0).path("to").asText()).isEqualTo("REQUESTED");
    }

    @Test
    void approvalOnATableConfirmsAndMovesCovers() {
        String id = idByCode(publicRequest(dinner, today, 3, phone()).body().path("bookingCode").asText());
        Res approved = action(agent, id, "approve", Map.of("tableId", t4.id()));
        assertThat(approved.status()).isEqualTo(200);
        assertThat(approved.status_()).isEqualTo("CONFIRMED");
        assertThat(approved.body().path("table").path("label").asText()).isEqualTo("T4");
        assertThat(approved.body().path("allowedNext").toString()).contains("ARRIVED", "NO_SHOW", "CANCELLED");

        JsonNode c = counters(dinner);
        assertThat(c.path("coversPending").asInt()).isZero();
        assertThat(c.path("coversConfirmed").asInt()).isEqualTo(3);
        assertThat(c.path("tablesReserved").asInt()).isEqualTo(1);
        assertThat(c.path("tablesTotal").asInt()).isEqualTo(4);
    }

    @Nested
    class BusinessRules {

        @Test
        void br01_slotMustRunOnTheDateAndNotHaveStarted() {
            venue.closed.add(today.plusDays(2));
            assertThat(publicRequest(dinner, today.plusDays(2), 2, phone()).code()).isEqualTo("BR-01");
            clock.set(Instant.parse("2026-11-18T17:30:00Z")); // 19:30 Cairo, dinner started
            assertThat(publicRequest(dinner, today, 2, phone()).code()).isEqualTo("BR-01");
            assertThat(publicRequest(late, today, 2, phone()).status()).isEqualTo(201);
        }

        @Test
        void br02_pendingRequestsHoldCapacity() {
            assertThat(publicRequest(brunch, today, 8, phone()).status()).isEqualTo(201);
            assertThat(publicRequest(brunch, today, 8, phone()).status()).isEqualTo(201);
            Res full = publicRequest(brunch, today, 8, phone()); // 16 + 8 > 20
            assertThat(full.status()).isEqualTo(409);
            assertThat(full.code()).isEqualTo("BR-02");
            assertThat(full.body().path("message").asText()).contains("Only 4 covers left");
            assertThat(publicRequest(brunch, today, 4, phone()).status()).isEqualTo(201);
        }

        @Test
        void br03_aTableCannotBeBookedTwiceInASlot() {
            String a = idByCode(publicRequest(dinner, today, 2, phone()).body().path("bookingCode").asText());
            String b = idByCode(publicRequest(dinner, today, 2, phone()).body().path("bookingCode").asText());
            assertThat(action(agent, a, "approve", Map.of("tableId", t4.id())).status()).isEqualTo(200);
            Res clash = action(agent, b, "approve", Map.of("tableId", t4.id()));
            assertThat(clash.status()).isEqualTo(409);
            assertThat(clash.code()).isEqualTo("BR-03");
            // a different slot on the same table is fine
            assertThat(direct(agent, late, 2, t4.id(), phone()).status()).isEqualTo(201);
        }

        @Test
        void br04_partyMustFitTheTable() {
            String id = idByCode(publicRequest(dinner, today, 6, phone()).body().path("bookingCode").asText());
            Res tooSmall = action(agent, id, "approve", Map.of("tableId", t4.id()));
            assertThat(tooSmall.status()).isEqualTo(400);
            assertThat(tooSmall.code()).isEqualTo("BR-04");
            assertThat(direct(agent, dinner, 1, t4.id(), phone()).code()).as("below minSeats").isEqualTo("BR-04");
            assertThat(publicRequest(dinner, today, 12, phone()).code()).as("larger than any table").isEqualTo("BR-04");
        }

        @Test
        void br05_bookingWindow() {
            assertThat(publicRequest(dinner, today.minusDays(1), 2, phone()).code()).isEqualTo("BR-05");
            assertThat(publicRequest(dinner, today.plusDays(31), 2, phone()).code()).isEqualTo("BR-05");
            assertThat(publicRequest(dinner, today.plusDays(30), 2, phone()).status()).isEqualTo(201);
            venue.windowDays = 7;
            assertThat(publicRequest(dinner, today.plusDays(8), 2, phone()).code()).isEqualTo("BR-05");
        }

        @Test
        void br06_blacklistedGuestIsDeclinedAutomatically() {
            String p = phone();
            guests.blacklistedPhones.add(FakeGuests.e164(p));
            Res r = publicRequest(dinner, today, 2, p);
            assertThat(r.status()).isEqualTo(403);
            assertThat(r.code()).isEqualTo("BR-06");
            assertThat(r.body().path("message").asText()).doesNotContain("blacklist");

            // the request is on record as DECLINED by the system, holding no covers
            Res list = call(HttpMethod.GET, "/api/venues/" + venue.id + "/reservations?date=" + today + "&status=DECLINED", admin, null);
            assertThat(list.body().size()).isEqualTo(1);
            String id = list.body().get(0).path("id").asText();
            assertThat(call(HttpMethod.GET, "/api/reservations/" + id + "/audit", admin, null).body().findValuesAsText("actorType"))
                    .containsExactly("PUBLIC", "SYSTEM");
            assertThat(counters(dinner).path("coversBooked").asInt()).isZero();

            assertThat(direct(admin, dinner, 2, null, p).code()).as("staff can't book them either").isEqualTo("BR-06");
        }

        @Test
        void br07_onlyRequestsCanBeApprovedOrDeclined() {
            String id = direct(agent, dinner, 2, t4.id(), phone()).id();
            assertThat(action(agent, id, "approve", Map.of("tableId", t4b.id())).code()).isEqualTo("BR-07");
            assertThat(action(agent, id, "decline", Map.of("reason", "no")).code()).isEqualTo("BR-07");
        }

        @Test
        void br08_noShowOnlyFromConfirmedAfterTheGracePeriod() {
            String requested = idByCode(publicRequest(dinner, today, 2, phone()).body().path("bookingCode").asText());
            assertThat(action(agent, requested, "no-show", null).code()).isEqualTo("BR-08");

            String id = direct(agent, dinner, 2, t2.id(), phone()).id();
            clock.set(Instant.parse("2026-11-18T17:14:00Z")); // 19:14, arrival 19:00, grace 15
            Res early = action(agent, id, "no-show", null);
            assertThat(early.status()).isEqualTo(409);
            assertThat(early.code()).isEqualTo("BR-08");
            clock.set(Instant.parse("2026-11-18T17:15:00Z"));
            Res ok = action(agent, id, "no-show", null);
            assertThat(ok.status()).isEqualTo(200);
            assertThat(ok.body().path("reservation").path("status").asText()).isEqualTo("NO_SHOW");
            assertThat(counters(dinner).path("coversConfirmed").asInt()).isZero();
        }

        @Test
        void br09_thirdNoShowBlacklistsTheGuest() {
            String p = phone();
            clock.set(Instant.parse("2026-11-17T12:00:00Z"));
            List<String> ids = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                FakeVenues.SlotDef slot = List.of(brunch, dinner, late).get(i);
                Map<String, Object> body = Map.of("date", today.toString(), "slotId", slot.id(), "partySize", 2,
                        "fullName", "Serial", "phone", p);
                ids.add(call(HttpMethod.POST, "/api/venues/" + venue.id + "/reservations", admin, body).id());
            }
            clock.set(Instant.parse("2026-11-19T00:00:00Z")); // after all three slots
            assertThat(action(admin, ids.get(0), "no-show", null).body().path("guestAutoBlacklisted").asBoolean()).isFalse();
            assertThat(action(admin, ids.get(1), "no-show", null).body().path("guestAutoBlacklisted").asBoolean()).isFalse();
            Res third = action(admin, ids.get(2), "no-show", null);
            assertThat(third.body().path("guestAutoBlacklisted").asBoolean()).isTrue();
            assertThat(third.body().path("reservation").path("statusReason").asText()).contains("BR-09");
        }

        @Test
        void br10_attendanceIsWhatActuallyArrived_evenMoreThanBooked() {
            String id = direct(agent, dinner, 4, t4.id(), phone()).id();
            Res nobody = action(agent, id, "check-in", Map.of("attendedMale", 0, "attendedFemale", 0));
            assertThat(nobody.status()).isEqualTo(400);
            assertThat(nobody.code()).isEqualTo("BR-10");
            Res extra = action(agent, id, "check-in", Map.of("attendedMale", 3, "attendedFemale", 3));
            assertThat(extra.status()).as("the host admits two more than booked").isEqualTo(200);
            assertThat(extra.status_()).isEqualTo("ARRIVED");
            assertThat(extra.body().path("attendedMale").asInt() + extra.body().path("attendedFemale").asInt()).isEqualTo(6);
            JsonNode c = counters(dinner);
            assertThat(c.path("coversSeated").asInt()).as("seats what actually arrived").isEqualTo(6);
            assertThat(c.path("coversConfirmed").asInt()).isZero();
            assertThat(call(HttpMethod.GET, "/api/reservations/" + id + "/audit", admin, null).body().findValuesAsText("reason"))
                    .contains("arrived 6, booked for 4 (+2)");
        }

        @Test
        void br12_invalidPhoneIsRejected() {
            long before = reservations.count();
            Res r = publicRequest(dinner, today, 2, "12345");
            assertThat(r.status()).isEqualTo(400);
            assertThat(r.code()).isEqualTo("BR-12");
            assertThat(reservations.count()).as("nothing saved").isEqualTo(before);
        }

        @Test
        void br13_onePhoneOneActiveBookingPerSlot() {
            String p = phone();
            assertThat(publicRequest(dinner, today, 2, p).status()).isEqualTo(201);
            Res dup = publicRequest(dinner, today, 2, "+2" + p);
            assertThat(dup.status()).isEqualTo(409);
            assertThat(dup.code()).isEqualTo("BR-13");
            assertThat(publicRequest(late, today, 2, p).status()).as("another slot the same day is fine").isEqualTo(201);
        }
    }

    @Test
    void requestsForEveryUpcomingDateAreInTheQueue() {
        String p = phone();
        publicRequest(dinner, today.plusDays(1), 2, p);          // tomorrow
        publicRequest(late, today.plusDays(5), 4, phone());        // next week
        publicRequest(brunch, today, 2, phone());                  // today
        Res queue = call(HttpMethod.GET, "/api/venues/" + venue.id + "/requests", agent, null);
        assertThat(queue.status()).isEqualTo(200);
        assertThat(queue.body().findValuesAsText("serviceDate"))
                .containsExactly(today.toString(), today.plusDays(1).toString(), today.plusDays(5).toString());
        clock.set(Instant.parse("2026-11-18T17:01:00Z")); // brunch is over
        assertThat(call(HttpMethod.GET, "/api/venues/" + venue.id + "/requests", agent, null).body().size()).isEqualTo(2);
        assertThat(call(HttpMethod.GET, "/api/venues/" + venue.id + "/requests", TestJwt.admin(UUID.randomUUID()), null)
                .body().size()).as("another organization sees nothing").isZero();
    }

    @Test
    void searchFindsABookingOnAnyDate() {
        String p = phone();
        String code = publicRequest(late, today.plusDays(3), 2, p).body().path("bookingCode").asText();
        Res byPhone = call(HttpMethod.GET, "/api/venues/" + venue.id + "/reservations/search?q=" + p, agent, null);
        assertThat(byPhone.body().findValuesAsText("bookingCode")).containsExactly(code);
        String spaced = p.substring(0, 4) + " " + p.substring(4, 7) + " " + p.substring(7);
        assertThat(call(HttpMethod.GET, "/api/venues/" + venue.id + "/reservations/search?q=" + spaced, agent, null)
                .body().findValuesAsText("bookingCode")).as("typed with spaces").containsExactly(code);
        Res byCode = call(HttpMethod.GET, "/api/venues/" + venue.id + "/reservations/search?q=" + code.toLowerCase(), agent, null);
        assertThat(byCode.body().findValuesAsText("serviceDate")).containsExactly(today.plusDays(3).toString());
        assertThat(call(HttpMethod.GET, "/api/venues/" + venue.id + "/reservations/search?q=" + p, TestJwt.agent(org, UUID.randomUUID()), null)
                .status()).isEqualTo(403);
    }

    // ------------------------------------------------------------------------------- VIP, walk-in, lifecycle

    @Test
    void highCaliberGuestIsConfirmedAtOnceOnTheSmallestFittingTable() {
        String p = phone();
        guests.vipPhones.add(FakeGuests.e164(p));
        Res r = publicRequest(dinner, today, 3, p);
        assertThat(r.status_()).isEqualTo("CONFIRMED");
        String id = idByCode(r.body().path("bookingCode").asText());
        Res full = call(HttpMethod.GET, "/api/reservations/" + id, admin, null);
        assertThat(full.body().path("table").path("label").asText()).isIn("T4", "T4B");
        assertThat(call(HttpMethod.GET, "/api/reservations/" + id + "/audit", admin, null).body().findValuesAsText("actorType"))
                .containsExactly("PUBLIC", "SYSTEM");
    }

    @Test
    void highCaliberGuestWithoutAFreeTableStaysARequest() {
        direct(admin, dinner, 6, t8.id(), phone());
        String p = phone();
        guests.vipPhones.add(FakeGuests.e164(p));
        assertThat(publicRequest(dinner, today, 6, p).status_()).isEqualTo("PENDING");
    }

    @Test
    void walkInIsSeatedInTheRunningSlotAndCountsAVisit() {
        clock.set(Instant.parse("2026-11-18T17:40:00Z")); // 19:40, dinner running
        String p = phone();
        Res r = call(HttpMethod.POST, "/api/venues/" + venue.id + "/walk-ins", agent, Map.of(
                "partySize", 3, "attendedMale", 1, "attendedFemale", 2, "fullName", "Walk In", "phone", p, "tableId", t4.id()));
        assertThat(r.status()).isEqualTo(201);
        assertThat(r.status_()).isEqualTo("ARRIVED");
        assertThat(r.body().path("slotName").asText()).isEqualTo("Slot 1");
        assertThat(r.body().path("source").asText()).isEqualTo("WALK_IN");
        assertThat(guests.visits(p, org)).isEqualTo(1);
        JsonNode c = counters(dinner);
        assertThat(c.path("walkIns").asInt()).isEqualTo(1);
        assertThat(c.path("coversSeated").asInt()).isEqualTo(3);
    }

    @Test
    void walkInAfterMidnightLandsInLastNightsSlot() {
        clock.set(Instant.parse("2026-11-18T23:30:00Z")); // 01:30 Cairo on the 19th; Slot 2 (22:00→02:00) of the 18th runs
        Res r = call(HttpMethod.POST, "/api/venues/" + venue.id + "/walk-ins", agent, Map.of(
                "partySize", 2, "attendedMale", 1, "attendedFemale", 1, "fullName", "Night Owl", "phone", phone()));
        assertThat(r.status()).isEqualTo(201);
        assertThat(r.body().path("slotName").asText()).isEqualTo("Slot 2");
        assertThat(r.body().path("serviceDate").asText()).isEqualTo("2026-11-18");
    }

    @Test
    void lateSlotBookingsMayArriveAfterMidnight() {
        Map<String, Object> body = Map.of("date", today.toString(), "slotId", late.id(), "partySize", 2,
                "fullName", "Late", "phone", phone(), "arrivalTime", "01:00");
        Res r = call(HttpMethod.POST, "/api/venues/" + venue.id + "/reservations", agent, body);
        assertThat(r.status()).isEqualTo(201);
        assertThat(r.body().path("arrivalAt").asText()).startsWith("2026-11-18T23:00"); // 01:00 Cairo on the 19th
        Map<String, Object> outside = new HashMap<>(body);
        outside.put("phone", phone());
        outside.put("arrivalTime", "03:00");
        assertThat(call(HttpMethod.POST, "/api/venues/" + venue.id + "/reservations", agent, outside).code()).isEqualTo("BR-01");
    }

    @Test
    void completingReleasesTheTableForTheSlot() {
        String id = direct(agent, dinner, 2, t2.id(), phone()).id();
        action(agent, id, "check-in", Map.of("attendedMale", 1, "attendedFemale", 1));
        assertThat(direct(agent, dinner, 2, t2.id(), phone()).code()).isEqualTo("BR-03");
        assertThat(action(agent, id, "complete", null).status_()).isEqualTo("COMPLETED");
        assertThat(direct(agent, dinner, 2, t2.id(), phone()).status()).isEqualTo(201);
    }

    @Test
    void everyTransitionIsAuditedWithItsActor() {
        String id = idByCode(publicRequest(dinner, today, 2, phone()).body().path("bookingCode").asText());
        action(agent, id, "approve", Map.of("tableId", t2.id()));
        action(agent, id, "check-in", Map.of("attendedMale", 2, "attendedFemale", 0));
        action(agent, id, "complete", null);
        Res audit = call(HttpMethod.GET, "/api/reservations/" + id + "/audit", admin, null);
        assertThat(audit.body().findValuesAsText("to")).containsExactly("REQUESTED", "CONFIRMED", "ARRIVED", "COMPLETED");
        assertThat(audit.body().findValuesAsText("actorType")).containsExactly("PUBLIC", "STAFF", "STAFF", "STAFF");
    }

    // ------------------------------------------------------------------------------- cancellation

    @Nested
    class Cancellation {

        String template() {
            return call(HttpMethod.POST, "/api/message-templates", admin, Map.of("title", "Fully booked",
                    "subject", "{{venueName}}: about your booking",
                    "body", "Dear {{guestName}}, we must cancel your table for {{partySize}} on {{date}} ({{bookingCode}}).")).id();
        }

        @Test
        void agentsCancelWithAnAdminWrittenMessageBeforeTheSlotStarts() {
            String tpl = template();
            assertThat(call(HttpMethod.POST, "/api/message-templates", agent,
                    Map.of("title", "x", "subject", "x", "body", "x")).status()).as("agents can't write messages").isEqualTo(403);
            String id = direct(agent, dinner, 2, t2.id(), phone()).id();

            Res preview = call(HttpMethod.GET, "/api/reservations/" + id + "/cancel-preview?templateId=" + tpl, agent, null);
            assertThat(preview.body().path("body").asText()).startsWith("Dear Direct").contains("for 2 on Wednesday 18 November 2026");

            Res cancelled = action(agent, id, "cancel", Map.of("templateId", tpl));
            assertThat(cancelled.status_()).isEqualTo("CANCELLED");
            assertThat(cancelled.body().path("statusReason").asText()).contains("Fully booked");
            assertThat(counters(dinner).path("coversBooked").asInt()).isZero();
        }

        @Test
        void afterTheSlotStartsOnlyAdminsMayCancel() {
            String tpl = template();
            String a = direct(agent, dinner, 2, t2.id(), phone()).id();
            String b = direct(agent, dinner, 2, t4.id(), phone()).id();
            clock.set(Instant.parse("2026-11-18T17:05:00Z"));
            assertThat(action(agent, a, "cancel", Map.of("templateId", tpl)).status()).isEqualTo(409);
            assertThat(action(admin, b, "cancel", Map.of("templateId", tpl)).status_()).isEqualTo("CANCELLED");
        }

        @Test
        void guestsCancelWithCodeAndPhoneBeforeTheSlot() {
            String p = phone();
            String code = publicRequest(dinner, today, 2, p).body().path("bookingCode").asText();
            assertThat(call(HttpMethod.POST, "/api/public/reservations/" + code + "/cancel", null,
                    Map.of("phone", "01009999999")).status()).as("wrong phone looks like no booking").isEqualTo(404);
            assertThat(call(HttpMethod.GET, "/api/public/reservations/" + code.toLowerCase() + "?phone=" + p, null, null)
                    .body().path("cancellable").asBoolean()).isTrue();
            Res r = call(HttpMethod.POST, "/api/public/reservations/" + code + "/cancel", null, Map.of("phone", "+2" + p));
            assertThat(r.status()).isEqualTo(200);
            assertThat(r.status_()).isEqualTo("CANCELLED");
            assertThat(counters(dinner).path("coversPending").asInt()).isZero();
        }

        @Test
        void guestsCannotCancelOnceTheSlotStarted() {
            String p = phone();
            String code = publicRequest(dinner, today, 2, p).body().path("bookingCode").asText();
            clock.set(Instant.parse("2026-11-18T17:00:00Z"));
            assertThat(call(HttpMethod.POST, "/api/public/reservations/" + code + "/cancel", null, Map.of("phone", p)).status())
                    .isEqualTo(409);
        }
    }

    // ------------------------------------------------------------------------------- concurrency

    @Nested
    class Concurrency {

        /** Two (here: ten) agents approving different requests onto the last free table at the same instant. */
        @Test
        void onlyOneApprovalCanWinTheSameTable() throws Exception {
            List<String> ids = new ArrayList<>();
            for (int i = 0; i < 10; i++) {
                ids.add(idByCode(publicRequest(dinner, today, 2, phone()).body().path("bookingCode").asText()));
            }
            CountDownLatch go = new CountDownLatch(1);
            List<Callable<Integer>> tasks = ids.stream().<Callable<Integer>>map(id -> () -> {
                go.await();
                return action(TestJwt.agent(org, venue.id), id, "approve", Map.of("tableId", t2.id())).status();
            }).toList();
            List<Integer> results = new ArrayList<>();
            try (var pool = Executors.newFixedThreadPool(10)) {
                List<Future<Integer>> futures = tasks.stream().map(pool::submit).toList();
                go.countDown();
                for (Future<Integer> f : futures) {
                    results.add(f.get());
                }
            }
            assertThat(results).containsOnly(200, 409);
            assertThat(results.stream().filter(s -> s == 200).count()).isEqualTo(1);
            assertThat(counters(dinner).path("tablesReserved").asInt()).isEqualTo(1);
        }

        /** Twenty bookings racing for a 20-cover slot, 3 covers each: exactly 6 fit, never more. */
        @Test
        void capacityIsNeverExceededUnderConcurrentBookings() throws Exception {
            CountDownLatch go = new CountDownLatch(1);
            List<String> phones = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                phones.add(phone());
            }
            List<Callable<Integer>> tasks = phones.stream().<Callable<Integer>>map(p -> () -> {
                go.await();
                return direct(admin, late, 3, null, p).status();
            }).toList();
            List<Integer> results = new ArrayList<>();
            try (var pool = Executors.newFixedThreadPool(20)) {
                List<Future<Integer>> futures = tasks.stream().map(pool::submit).toList();
                go.countDown();
                for (Future<Integer> f : futures) {
                    results.add(f.get());
                }
            }
            assertThat(results.stream().filter(s -> s == 201).count()).isEqualTo(6);
            assertThat(results.stream().filter(s -> s == 409).count()).isEqualTo(14);
            JsonNode c = counters(late);
            assertThat(c.path("coversBooked").asInt()).isEqualTo(18).isLessThanOrEqualTo(c.path("capacity").asInt());
        }
    }

    // ------------------------------------------------------------------------------- resilience & isolation

    @Test
    void aDownstreamOutageIs503AndSavesNothing() {
        long before = reservations.count();
        guests.down = true;
        Res r = publicRequest(dinner, today, 2, phone());
        assertThat(r.status()).isEqualTo(503);
        assertThat(r.code()).isEqualTo("SERVICE_UNAVAILABLE");
        guests.down = false;
        venues.down = true;
        assertThat(direct(agent, dinner, 2, null, phone()).status()).isEqualTo(503);
        venues.down = false;
        assertThat(reservations.count()).isEqualTo(before);
        assertThat(counters(dinner).path("coversBooked").asInt()).isZero();
    }

    @Test
    void organizationsAndVenuesAreIsolated() {
        String id = direct(admin, dinner, 2, t2.id(), phone()).id();
        UUID otherOrg = UUID.randomUUID();
        String otherAdmin = TestJwt.admin(otherOrg);
        assertThat(call(HttpMethod.GET, "/api/reservations/" + id, otherAdmin, null).status()).isEqualTo(404);
        assertThat(action(otherAdmin, id, "cancel", Map.of("templateId", UUID.randomUUID())).status()).isEqualTo(404);
        assertThat(call(HttpMethod.GET, "/api/venues/" + venue.id + "/reservations?date=" + today, otherAdmin, null)
                .body().size()).isZero();
        assertThat(direct(otherAdmin, dinner, 2, null, phone()).status()).as("another org's venue").isEqualTo(404);

        String agentElsewhere = TestJwt.agent(org, UUID.randomUUID());
        assertThat(call(HttpMethod.GET, "/api/reservations/" + id, agentElsewhere, null).status()).isEqualTo(403);
        assertThat(call(HttpMethod.GET, "/api/venues/" + venue.id + "/reservations?date=" + today, agentElsewhere, null)
                .status()).isEqualTo(403);
    }

    @Test
    void publicAvailabilityShowsStatesNotNumbers() {
        for (int i = 0; i < 5; i++) {
            publicRequest(brunch, today, 4, phone());
        }
        Res r = call(HttpMethod.GET, "/api/public/venues/" + orgSlug + "/lune/availability?date=" + today + "&partySize=2", null, null);
        assertThat(r.status()).isEqualTo(200);
        assertThat(r.body().path("slots").findValuesAsText("state")).containsExactly("FULL", "AVAILABLE", "AVAILABLE");
        assertThat(r.body().path("slots").get(0).has("capacity")).isFalse();
        clock.advance(Duration.ofHours(3)); // 17:00 Cairo
        assertThat(call(HttpMethod.GET, "/api/public/venues/" + orgSlug + "/lune/availability?date=" + today + "&partySize=2",
                null, null).body().path("slots").findValuesAsText("state")).containsExactly("STARTED", "AVAILABLE", "AVAILABLE");
    }

    @Test
    void tablesViewShowsEachTablesState() {
        String req = idByCode(publicRequest(dinner, today, 2, phone()).body().path("bookingCode").asText());
        action(agent, req, "approve", Map.of("tableId", t2.id()));
        String seated = direct(agent, dinner, 4, t4.id(), phone()).id();
        action(agent, seated, "check-in", Map.of("attendedMale", 2, "attendedFemale", 2));
        Res board = call(HttpMethod.GET, "/api/venues/" + venue.id + "/availability?date=" + today + "&slotId=" + dinner.id(), agent, null);
        Map<String, String> states = new HashMap<>();
        board.body().path("tables").forEach(t -> states.put(t.path("label").asText(), t.path("state").asText()));
        assertThat(states).containsEntry("T2", "RESERVED").containsEntry("T4", "SEATED")
                .containsEntry("T4B", "FREE").containsEntry("T8", "FREE");
    }
}
