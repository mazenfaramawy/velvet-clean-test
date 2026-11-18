package com.werkhaus.velvet.venue.seed;

import com.werkhaus.velvet.common.demo.DemoIds;
import com.werkhaus.velvet.venue.domain.Area;
import com.werkhaus.velvet.venue.domain.AreaType;
import com.werkhaus.velvet.venue.domain.BlackoutDate;
import com.werkhaus.velvet.venue.domain.DiningTable;
import com.werkhaus.velvet.venue.domain.TimeSlot;
import com.werkhaus.velvet.venue.domain.Venue;
import com.werkhaus.velvet.venue.repository.AreaRepository;
import com.werkhaus.velvet.venue.repository.BlackoutDateRepository;
import com.werkhaus.velvet.venue.repository.DiningTableRepository;
import com.werkhaus.velvet.venue.repository.TimeSlotRepository;
import com.werkhaus.velvet.venue.repository.VenueRepository;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.EnumSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Demo venues for "Demo Hospitality Group" (velvet.seed.demo=true): two venues, indoor + outdoor
 * areas, 18 tables each, and the three nightly slots. Idempotent; never runs in production.
 */
@Component
public class VenueSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(VenueSeeder.class);

    private final boolean enabled;
    private final VenueRepository venues;
    private final AreaRepository areas;
    private final DiningTableRepository tables;
    private final TimeSlotRepository slots;
    private final BlackoutDateRepository blackouts;
    private final Clock clock;

    public VenueSeeder(@Value("${velvet.seed.demo:false}") boolean enabled, VenueRepository venues, AreaRepository areas,
                       DiningTableRepository tables, TimeSlotRepository slots, BlackoutDateRepository blackouts, Clock clock) {
        this.enabled = enabled;
        this.venues = venues;
        this.areas = areas;
        this.tables = tables;
        this.slots = slots;
        this.blackouts = blackouts;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!enabled || venues.existsById(DemoIds.VENUE_LUNE)) {
            return;
        }
        Venue lune = venue(DemoIds.VENUE_LUNE, "Lune Rooftop", "lune-rooftop", 90,
                "Rooftop dining and late lounge above the Nile.", "26th of July St, Zamalek, Cairo", "+20227350000");
        floor(lune, "Indoor", AreaType.INDOOR, "T", new int[][] {
                {1, 2}, {1, 2}, {1, 2}, {2, 4}, {2, 4}, {2, 4}, {2, 4}, {4, 6}, {4, 6}, {6, 8}});
        floor(lune, "Terrace", AreaType.OUTDOOR, "R", new int[][] {
                {1, 2}, {1, 2}, {2, 4}, {2, 4}, {2, 4}, {4, 6}, {4, 6}, {8, 10}});
        nightlySlots(lune);
        blackouts.save(new BlackoutDate(lune, LocalDate.now(clock.withZone(ZoneId.of("Africa/Cairo"))).plusDays(21),
                "Private event"));

        Venue cedar = venue(DemoIds.VENUE_CEDAR, "Cedar House", "cedar-house", 70,
                "Garden restaurant with a long bar.", "Road 9, Maadi, Cairo", "+20225250000");
        floor(cedar, "Dining Room", AreaType.INDOOR, "D", new int[][] {
                {1, 2}, {1, 2}, {2, 4}, {2, 4}, {2, 4}, {2, 4}, {4, 6}, {4, 6}, {6, 8}, {6, 8}});
        floor(cedar, "Garden", AreaType.OUTDOOR, "G", new int[][] {
                {1, 2}, {2, 4}, {2, 4}, {2, 4}, {4, 6}, {4, 6}, {6, 8}, {8, 12}});
        nightlySlots(cedar);

        log.info("Seeded demo venues: Lune Rooftop, Cedar House (18 tables, 3 slots each)");
    }

    private Venue venue(java.util.UUID id, String name, String slug, int capacity, String description,
                        String address, String phone) {
        Venue v = new Venue(DemoIds.ORGANIZATION, name, slug, "Africa/Cairo", capacity).withFixedId(id);
        v.updateDetails(null, null, description, address, phone);
        return venues.save(v);
    }

    private void floor(Venue venue, String areaName, AreaType type, String prefix, int[][] seats) {
        Area area = areas.save(new Area(venue, areaName, type, type == AreaType.INDOOR ? 0 : 1)
                .withFixedId(DemoIds.area(venue.getId(), areaName)));
        for (int i = 0; i < seats.length; i++) {
            String label = prefix + (i + 1);
            tables.save(new DiningTable(area, label, seats[i][0], seats[i][1], i)
                    .withFixedId(DemoIds.table(venue.getId(), label)));
        }
    }

    private void nightlySlots(Venue venue) {
        EnumSet<DayOfWeek> everyDay = EnumSet.allOf(DayOfWeek.class);
        slot(venue, "Brunch", everyDay, "16:00", "19:00", 0);
        slot(venue, "Slot 1", everyDay, "19:00", "22:00", 1);
        slot(venue, "Slot 2", everyDay, "22:00", "00:00", 2);
    }

    private void slot(Venue venue, String name, EnumSet<DayOfWeek> days, String start, String end, int order) {
        slots.save(new TimeSlot(venue, name, days, LocalTime.parse(start), LocalTime.parse(end), null, order)
                .withFixedId(DemoIds.slot(venue.getId(), name)));
    }
}
