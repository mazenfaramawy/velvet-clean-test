package com.werkhaus.velvet.event.seed;

import com.werkhaus.velvet.common.demo.DemoGuests;
import com.werkhaus.velvet.common.demo.DemoIds;
import com.werkhaus.velvet.event.domain.Event;
import com.werkhaus.velvet.event.domain.Pass;
import com.werkhaus.velvet.event.repository.EventRepository;
import com.werkhaus.velvet.event.repository.PassRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Demo: "Nile Sessions" tonight at Lune Rooftop (22:00 → 02:00) with six passes, one already scanned. */
@Component
public class EventSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(EventSeeder.class);
    /** Public page: /e/nile-sessions */
    static final String SLUG = "nile-sessions";

    private final boolean enabled;
    private final EventRepository events;
    private final PassRepository passes;
    private final Clock clock;

    public EventSeeder(@Value("${velvet.seed.demo:false}") boolean enabled, EventRepository events, PassRepository passes, Clock clock) {
        this.enabled = enabled;
        this.events = events;
        this.passes = passes;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        var id = DemoIds.derived("event", "nile-sessions");
        if (!enabled || events.existsById(id)) {
            return;
        }
        LocalDate today = LocalDate.now(clock.withZone(ZoneId.of("Africa/Cairo")));
        Event e = events.saveAndFlush(new Event(DemoIds.ORGANIZATION, DemoIds.VENUE_LUNE, "Lune Rooftop", "Nile Sessions",
                "Live DJ on the rooftop, dress code smart.", today, LocalTime.of(22, 0), LocalTime.of(2, 0),
                "Africa/Cairo", 120, DemoIds.ADMIN).withFixedId(id).withSlug(SLUG));
        e.configurePage(true, true, 6, "Smart casual. 21+ with ID. Doors close at 1 AM.");
        events.saveAndFlush(e);
        for (int g : new int[] {1, 2, 5, 11, 13, 25}) {
            Pass p = new Pass(e, DemoIds.guest(g), DemoGuests.name(g), DemoGuests.phone(g), DemoGuests.email(g),
                    g == 13 ? 4 : 2, DemoIds.ADMIN).withFixedId(DemoIds.derived("pass", g));
            if (g == 5) {
                p.markCheckedInForSeed(clock.instant());
            }
            passes.save(p);
        }
        log.info("Seeded demo event '{}' on {} with 6 passes", e.getName(), today);
    }
}
