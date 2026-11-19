package com.werkhaus.velvet.reservation.support;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.security.CurrentUser;
import com.werkhaus.velvet.common.service.ServiceCallContext;
import com.werkhaus.velvet.reservation.client.VenueClient;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory venue-service with the same contract and the same organization scoping (a caller from
 * another organization gets 404). Slots run every day; windows computed in Africa/Cairo.
 */
public class FakeVenues implements VenueClient {

    public static final ZoneId CAIRO = ZoneId.of("Africa/Cairo");

    public record SlotDef(UUID id, String name, LocalTime start, LocalTime end, int capacity) {
    }

    public static final class Venue {
        public final UUID id = UUID.randomUUID();
        public final UUID org;
        public final String slug;
        public final List<SlotDef> slots = new ArrayList<>();
        public final List<Table> tables = new ArrayList<>();
        public final Set<LocalDate> closed = ConcurrentHashMap.newKeySet();
        public int windowDays = 30;
        public int graceMinutes = 15;
        public boolean autoConfirmVip = true;

        Venue(UUID org, String slug) {
            this.org = org;
            this.slug = slug;
        }

        public SlotDef slot(String name, String start, String end, int capacity) {
            SlotDef s = new SlotDef(UUID.randomUUID(), name, LocalTime.parse(start), LocalTime.parse(end), capacity);
            slots.add(s);
            return s;
        }

        public Table table(String label, int min, int max) {
            Table t = new Table(UUID.randomUUID(), UUID.randomUUID(), "Indoor", label, min, max);
            tables.add(t);
            return t;
        }
    }

    private final Map<UUID, Venue> venues = new ConcurrentHashMap<>();
    private final Map<String, String> orgSlugs = new ConcurrentHashMap<>();
    private final CurrentUser currentUser;
    private final Clock clock;
    public volatile boolean down;

    public FakeVenues(CurrentUser currentUser, Clock clock) {
        this.currentUser = currentUser;
        this.clock = clock;
    }

    public Venue add(UUID org, String orgSlug, String venueSlug) {
        Venue v = new Venue(org, venueSlug);
        venues.put(v.id, v);
        orgSlugs.put(org.toString(), orgSlug);
        return v;
    }

    @Override
    public PublicVenue publicVenue(String orgSlug, String venueSlug) {
        failIfDown();
        return venues.values().stream()
                .filter(v -> v.slug.equals(venueSlug) && orgSlug.equals(orgSlugs.get(v.org.toString())))
                .findFirst()
                .map(v -> new PublicVenue(v.id, v.org, "Org", "Venue " + v.slug, v.slug, CAIRO.getId(), today(), today().plusDays(v.windowDays)))
                .orElseThrow(() -> ApiException.notFound("Venue", venueSlug));
    }

    @Override
    public Snapshot snapshot(UUID venueId, LocalDate date) {
        failIfDown();
        Venue v = venues.get(venueId);
        UUID caller = ServiceCallContext.currentOrganization() != null
                ? ServiceCallContext.currentOrganization() : currentUser.organizationId();
        if (v == null || !v.org.equals(caller)) {
            throw ApiException.notFound("Venue", venueId);
        }
        boolean closed = v.closed.contains(date);
        List<Slot> slots = closed ? List.of() : v.slots.stream().map(s -> {
            var start = date.atTime(s.start()).atZone(CAIRO);
            var end = (s.end().isAfter(s.start()) ? date : date.plusDays(1)).atTime(s.end()).atZone(CAIRO);
            return new Slot(s.id(), s.name(), s.start(), s.end(), start.toInstant(), end.toInstant(), s.capacity());
        }).toList();
        return new Snapshot(v.id, v.org, "Venue " + v.slug, CAIRO.getId(), 100, v.windowDays, v.graceMinutes,
                v.autoConfirmVip, date, today(), closed, closed ? "Private event" : null, slots, List.copyOf(v.tables));
    }

    public LocalDate today() {
        return LocalDate.now(clock.withZone(CAIRO));
    }

    private void failIfDown() {
        if (down) {
            throw ApiException.serviceUnavailable("venue-service", null);
        }
    }
}
