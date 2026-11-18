package com.werkhaus.velvet.guest.seed;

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

    /** name, phone (E.164), email, category (V/R/N), visits, no-shows, labels (comma) */
    private static final String[][] GUESTS = {
            {"Laila Mansour", "+201001112233", "laila.mansour@example.com", "V", "14", "0", "Window seat,Anniversary"},
            {"Omar Khaled", "+201002223344", "omar.k@example.com", "V", "22", "0", "Regular at bar"},
            {"Hana Youssef", "+201003334455", null, "R", "6", "0", "Nut allergy"},
            {"Mostafa Ibrahim", "+201004445566", "mostafa.i@example.com", "R", "4", "1", ""},
            {"Yasmin Fawzy", "+201005556677", "yasmin.f@example.com", "V", "9", "0", "Birthday"},
            {"Karim Nabil", "+201006667788", null, "R", "3", "0", "Vegetarian"},
            {"Salma Ashraf", "+201007778899", "salma.a@example.com", "N", "0", "0", ""},
            {"Ahmed Samy", "+201008889900", null, "R", "5", "2", ""},
            {"Nadine Hosny", "+201009990011", "nadine.h@example.com", "V", "11", "0", "Window seat"},
            {"Tarek Fahmy", "+201110001122", null, "R", "2", "0", ""},
            {"Dina Saleh", "+201111112233", "dina.s@example.com", "R", "7", "0", "Birthday,Vegetarian"},
            {"Ziad Mounir", "+201112223344", null, "N", "1", "0", ""},
            {"Rana Abdelaziz", "+201113334455", "rana.a@example.com", "V", "16", "0", "Anniversary"},
            {"Youssef Hamdy", "+201114445566", null, "R", "3", "1", ""},
            {"Mariam Lotfy", "+201115556677", "mariam.l@example.com", "R", "4", "0", "Nut allergy"},
            {"Seif Adel", "+201116667788", null, "N", "0", "0", ""},
            {"Habiba Sherif", "+201117778899", "habiba.s@example.com", "R", "5", "0", "Window seat"},
            {"Mahmoud Reda", "+201118889900", null, "R", "2", "0", ""},
            {"Farida Gamal", "+201200001122", "farida.g@example.com", "V", "8", "0", "Birthday"},
            {"Hazem Salah", "+201201112233", null, "R", "1", "3", ""},
            {"Nour El Din", "+201202223344", "nour.eldin@example.com", "R", "6", "0", "Regular at bar"},
            {"Jana Wael", "+201203334455", null, "N", "0", "0", "Vegetarian"},
            {"Adham Fouad", "+201204445566", "adham.f@example.com", "R", "3", "0", ""},
            {"Malak Hesham", "+201205556677", null, "R", "2", "1", ""},
            {"Khaled Morsy", "+201206667788", "khaled.m@example.com", "V", "19", "0", "Window seat,Regular at bar"},
            {"Lina Badawy", "+201207778899", null, "N", "0", "0", ""},
            {"Hassan Ezzat", "+201550001122", "hassan.e@example.com", "R", "4", "0", "Anniversary"},
            {"Aya Mamdouh", "+201551112233", null, "R", "1", "0", "Nut allergy"},
            {"Sherif Kamel", "+201552223344", "sherif.k@example.com", "N", "0", "0", ""},
            {"Rania Soliman", "+201553334455", "rania.s@example.com", "V", "12", "0", "Birthday,Window seat"},
    };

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
