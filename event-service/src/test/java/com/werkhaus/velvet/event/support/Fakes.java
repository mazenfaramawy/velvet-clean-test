package com.werkhaus.velvet.event.support;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.security.CurrentUser;
import com.werkhaus.velvet.event.client.GuestClient;
import com.werkhaus.velvet.event.client.VenueClient;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** In-memory venue- and guest-service with the same organization / venue scoping as the real ones. */
@TestConfiguration(proxyBeanMethods = false)
public class Fakes {

    /** Friday 20 Nov 2026, 20:00 in Cairo. */
    public static final Instant NOW = Instant.parse("2026-11-20T18:00:00Z");

    @Bean
    @Primary
    MutableClock testClock() {
        return new MutableClock(NOW);
    }

    @Bean
    @Primary
    FakeVenues fakeVenues(CurrentUser currentUser) {
        return new FakeVenues(currentUser);
    }

    @Bean
    @Primary
    FakeGuests fakeGuests(CurrentUser currentUser) {
        return new FakeGuests(currentUser);
    }

    public static class FakeVenues implements VenueClient {
        private final Map<UUID, UUID> orgOf = new ConcurrentHashMap<>();
        private final CurrentUser currentUser;

        FakeVenues(CurrentUser currentUser) {
            this.currentUser = currentUser;
        }

        public UUID add(UUID org) {
            UUID id = UUID.randomUUID();
            orgOf.put(id, org);
            return id;
        }

        @Override
        public Venue venue(UUID id) {
            if (!currentUser.organizationId().equals(orgOf.get(id))) {
                throw ApiException.notFound("Venue", id);
            }
            if (!currentUser.principal().canAccessVenue(id)) {
                throw ApiException.forbidden("not assigned");
            }
            return new Venue(id, "Lune", true, new Policy("Africa/Cairo"));
        }

        /** Every venue has the same two tables, in one area. */
        public static final UUID AREA = UUID.fromString("00000000-0000-4000-a000-0000000000a1");
        public static final UUID TABLE_1 = UUID.fromString("00000000-0000-4000-a000-0000000000b1");
        public static final UUID TABLE_2 = UUID.fromString("00000000-0000-4000-a000-0000000000b2");

        @Override
        public java.util.List<Table> tables(UUID id) {
            venue(id);
            return java.util.List.of(new Table(TABLE_1, AREA, "T1", 2, 4, true), new Table(TABLE_2, AREA, "T2", 4, 8, true));
        }

        @Override
        public java.util.List<Area> areas(UUID id) {
            venue(id);
            return java.util.List.of(new Area(AREA, "Terrace"));
        }
    }

    public static class FakeGuests implements GuestClient {
        private final Map<String, Guest> byPhone = new ConcurrentHashMap<>();
        public final Set<String> blacklisted = ConcurrentHashMap.newKeySet();
        private final CurrentUser currentUser;

        FakeGuests(CurrentUser currentUser) {
            this.currentUser = currentUser;
        }

        @Override
        public Match findOrCreate(FindOrCreate r) {
            if (!currentUser.organizationId().equals(r.organizationId())) {
                throw ApiException.forbidden("Organization mismatch");
            }
            String phone = "+20" + r.phone().replaceAll("\\D", "").replaceFirst("^(0020|20|0)", "");
            Guest g = byPhone.computeIfAbsent(r.organizationId() + phone,
                    k -> new Guest(UUID.randomUUID(), r.fullName(), phone, r.email(), false));
            return new Match(new Guest(g.id(), g.fullName(), g.phone(), g.email(), blacklisted.contains(phone)), false);
        }
    }
}
