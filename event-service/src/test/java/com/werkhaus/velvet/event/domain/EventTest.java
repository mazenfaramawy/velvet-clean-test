package com.werkhaus.velvet.event.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.werkhaus.velvet.common.error.ApiException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** BR-11 date window, and the pass basics. */
class EventTest {

    final LocalDate friday = LocalDate.of(2026, 11, 20);

    Event event(String start, String end) {
        return new Event(UUID.randomUUID(), UUID.randomUUID(), "Lune", "Nile Sessions", null, friday,
                LocalTime.parse(start), LocalTime.parse(end), "Africa/Cairo", 100, null);
    }

    @Test
    void passesWorkOnTheEventDateOnly() {
        Event e = event("19:00", "23:00");
        assertThat(e.admitsOn(Instant.parse("2026-11-20T08:00:00Z"))).isTrue();   // Friday 10:00 Cairo
        assertThat(e.admitsOn(Instant.parse("2026-11-19T21:59:00Z"))).isFalse();  // Thursday 23:59 Cairo
        assertThat(e.admitsOn(Instant.parse("2026-11-21T08:00:00Z"))).isFalse();  // Saturday
    }

    @Test
    void lateEventsKeepAdmittingPastMidnightUntilTheyEnd() {
        Event e = event("22:00", "02:00");
        assertThat(e.getEndsAt()).isEqualTo(Instant.parse("2026-11-21T00:00:00Z")); // 02:00 Saturday Cairo
        assertThat(e.admitsOn(Instant.parse("2026-11-20T23:30:00Z"))).isTrue();      // 01:30 Saturday Cairo
        assertThat(e.admitsOn(Instant.parse("2026-11-21T00:00:00Z"))).isFalse();     // 02:00, over
    }

    @Test
    void capacityCannotDropBelowIssuedPasses() {
        Event e = event("19:00", "23:00");
        assertThatThrownBy(() -> e.update(null, null, 10, 12)).isInstanceOf(ApiException.class);
        e.update(null, null, 12, 12);
        assertThat(e.getCapacity()).isEqualTo(12);
    }

    @Test
    void passesHaveUnguessableTokensAndShortCodes() {
        Pass p = new Pass(event("19:00", "23:00"), UUID.randomUUID(), "Laila", "+201001112233", null, 2, null);
        assertThat(p.getCode()).matches("^[0-9A-HJKMNP-TV-Z]{8}$");
        assertThat(p.getToken()).hasSize(43); // 256 bits, base64url
        assertThat(p.qrPayload()).startsWith(Pass.QR_PREFIX);
    }

    @Test
    void onlyUnusedPassesCanBeRevoked() {
        Pass p = new Pass(event("19:00", "23:00"), UUID.randomUUID(), "Laila", "+201001112233", null, 1, null);
        p.revoke(Instant.now());
        assertThat(p.getStatus()).isEqualTo(PassStatus.REVOKED);
        assertThatThrownBy(() -> p.revoke(Instant.now())).isInstanceOf(ApiException.class);
    }

    @Test
    void publicAddressesAreReadableAndUnique() {
        assertThat(Event.slugify("Día de Muertos!! 🎉")).isEqualTo("dia-de-muertos");
        assertThat(Event.slugify("  ")).isEqualTo("event");
        Event a = event("19:00", "23:00");
        Event b = event("19:00", "23:00");
        assertThat(a.getSlug()).matches("^nile-sessions-[a-z0-9]{4}$");
        assertThat(a.getSlug()).isNotEqualTo(b.getSlug()); // 30^4 suffixes; the service also checks
    }

    @Test
    void onlyAPublishedRunningEventTakesRequests() {
        Event e = event("22:00", "02:00");
        Instant during = Instant.parse("2026-11-20T21:00:00Z");
        assertThat(e.takesRequests(during)).as("not published yet").isFalse();
        e.configurePage(true, null, 4, "21+");
        assertThat(e.takesRequests(during)).isTrue();
        assertThat(e.takesRequests(e.getEndsAt())).as("over").isFalse();
        assertThat(e.getMaxGroupSize()).isEqualTo(4);
        assertThatThrownBy(() -> e.configurePage(null, null, 21, null)).isInstanceOf(ApiException.class);
        e.cancel();
        assertThat(e.isPublished()).as("cancelling takes the page down").isFalse();
        assertThatThrownBy(() -> e.configurePage(true, null, null, null)).isInstanceOf(ApiException.class);
    }

    @Test
    void aPassWithSomeoneInsideCannotBeRevoked() {
        Pass p = new Pass(event("19:00", "23:00"), UUID.randomUUID(), "Laila", "+201001112233", null, 4, null);
        assertThat(p.remaining()).isEqualTo(4);
        p.markCheckedInForSeed(Instant.now());
        assertThat(p.remaining()).isZero();
        assertThatThrownBy(() -> p.revoke(Instant.now())).isInstanceOf(ApiException.class)
                .hasMessageContaining("already inside");
    }
}
