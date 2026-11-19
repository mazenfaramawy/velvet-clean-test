package com.werkhaus.velvet.guest.seed;

import com.werkhaus.velvet.common.demo.DemoGuests;
import com.werkhaus.velvet.common.demo.DemoIds;
import com.werkhaus.velvet.guest.domain.Guest;
import com.werkhaus.velvet.guest.domain.GuestCategory;
import com.werkhaus.velvet.guest.domain.GuestNote;
import com.werkhaus.velvet.guest.domain.GuestTag;
import com.werkhaus.velvet.guest.repository.GuestCategoryRepository;
import com.werkhaus.velvet.guest.repository.GuestNoteRepository;
import com.werkhaus.velvet.guest.repository.GuestRepository;
import com.werkhaus.velvet.guest.repository.GuestTagRepository;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** ~30 demo guests for "Demo Hospitality Group" with categories, labels, history and one blacklist. */
@Component
public class GuestSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(GuestSeeder.class);
    private static final UUID ORG = DemoIds.ORGANIZATION;

    private static final String[][] GUESTS = DemoGuests.ALL;

    private final boolean enabled;
    private final GuestRepository guests;
    private final GuestCategoryRepository categories;
    private final GuestTagRepository tags;
    private final GuestNoteRepository notes;
    private final Clock clock;

    public GuestSeeder(@Value("${velvet.seed.demo:false}") boolean enabled, GuestRepository guests,
                       GuestCategoryRepository categories, GuestTagRepository tags, GuestNoteRepository notes, Clock clock) {
        this.enabled = enabled;
        this.guests = guests;
        this.categories = categories;
        this.tags = tags;
        this.notes = notes;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!enabled || guests.existsById(DemoIds.guest(1))) {
            return;
        }
        GuestCategory vip = categories.save(new GuestCategory(ORG, "VIP", "#B08D57", true, 0)
                .withFixedId(DemoIds.derived("category", "VIP")));
        GuestCategory regular = categories.save(new GuestCategory(ORG, "Regular", "#5B6B73", false, 1)
                .withFixedId(DemoIds.derived("category", "Regular")));
        GuestCategory first = categories.save(new GuestCategory(ORG, "New", "#2F6B4F", false, 2)
                .withFixedId(DemoIds.derived("category", "New")));

        List<GuestTag> allTags = new ArrayList<>();
        for (String[] t : new String[][] {{"Birthday", "#B08D57"}, {"Anniversary", "#8E3B5B"}, {"Window seat", "#3E5C76"},
                {"Nut allergy", "#B3261E"}, {"Vegetarian", "#2F6B4F"}, {"Regular at bar", "#4A1426"}}) {
            allTags.add(tags.save(new GuestTag(ORG, t[0], t[1], DemoIds.ADMIN).withFixedId(DemoIds.derived("tag", t[0]))));
        }

        for (int i = 0; i < GUESTS.length; i++) {
            String[] g = GUESTS[i];
            Guest guest = new Guest(ORG, g[0], g[1], g[2]).withFixedId(DemoIds.guest(i + 1));
            guest.categorize(switch (g[3]) {
                case "V" -> vip;
                case "N" -> first;
                default -> regular;
            });
            int visits = Integer.parseInt(g[4]);
            for (int v = 0; v < visits; v++) {
                guest.recordVisit(clock.instant().minus(Duration.ofDays(7L * (visits - v))));
            }
            for (int n = 0; n < Integer.parseInt(g[5]); n++) {
                guest.recordNoShow();
            }
            if (!g[6].isBlank()) {
                List<String> wanted = List.of(g[6].split(","));
                guest.replaceTags(allTags.stream().filter(t -> wanted.contains(t.getName())).toList());
            }
            if (guest.getNoShowCount() >= 3) {
                guest.blacklist(null, "Automatic: 3 no-shows (BR-09, threshold 3)", clock.instant().minus(Duration.ofDays(10)));
            }
            guests.save(guest);
            if (i == 0) {
                notes.save(new GuestNote(guest, DemoIds.ADMIN, "Mariam Adel",
                        "Prefers the corner table on the terrace. Usually orders sparkling water on arrival."));
            }
            if (i == 2) {
                notes.save(new GuestNote(guest, DemoIds.AGENT_NOUR, "Nour Hassan",
                        "Severe nut allergy: tell the kitchen when seating."));
            }
        }
        log.info("Seeded {} demo guests, 3 categories, {} labels", GUESTS.length, allTags.size());
    }
}
