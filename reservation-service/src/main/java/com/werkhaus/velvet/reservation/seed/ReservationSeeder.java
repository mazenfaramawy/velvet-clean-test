package com.werkhaus.velvet.reservation.seed;

import com.werkhaus.velvet.common.audit.AuditEvent;
import com.werkhaus.velvet.common.demo.DemoGuests;
import com.werkhaus.velvet.common.demo.DemoIds;
import com.werkhaus.velvet.reservation.domain.BookingCodes;
import com.werkhaus.velvet.reservation.domain.MessageTemplate;
import com.werkhaus.velvet.reservation.domain.Reservation;
import com.werkhaus.velvet.reservation.domain.ReservationAuditEntry;
import com.werkhaus.velvet.reservation.domain.ReservationSource;
import com.werkhaus.velvet.reservation.domain.ReservationStatus;
import com.werkhaus.velvet.reservation.domain.SlotCapacity;
import com.werkhaus.velvet.reservation.repository.MessageTemplateRepository;
import com.werkhaus.velvet.reservation.repository.ReservationAuditRepository;
import com.werkhaus.velvet.reservation.repository.ReservationRepository;
import com.werkhaus.velvet.reservation.repository.SlotCapacityRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Demo reservations for today and tomorrow (venue-local) across every status, at both demo venues,
 * with audit trails and matching capacity counters; plus default cancellation messages.
 * Booking DEM0C0DE (tomorrow, Lune Rooftop, phone 0100 222 3344) is fixed for trying public cancel.
 */
@Component
public class ReservationSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ReservationSeeder.class);
    private static final ZoneId CAIRO = ZoneId.of("Africa/Cairo");
    private static final UUID ORG = DemoIds.ORGANIZATION;
    public static final String DEMO_CODE = "DEM0C0DE";

    private record SlotDef(String name, LocalTime start, LocalTime end) {
    }

    private static final SlotDef BRUNCH = new SlotDef("Brunch", LocalTime.of(16, 0), LocalTime.of(19, 0));
    private static final SlotDef SLOT1 = new SlotDef("Slot 1", LocalTime.of(19, 0), LocalTime.of(22, 0));
    private static final SlotDef SLOT2 = new SlotDef("Slot 2", LocalTime.of(22, 0), LocalTime.of(0, 0));

    private final boolean enabled;
    private final ReservationRepository reservations;
    private final ReservationAuditRepository audit;
    private final SlotCapacityRepository capacities;
    private final MessageTemplateRepository templates;
    private final Clock clock;
    private final Map<SlotCapacity.Key, SlotCapacity> capacityRows = new HashMap<>();

    public ReservationSeeder(@Value("${velvet.seed.demo:false}") boolean enabled, ReservationRepository reservations,
                             ReservationAuditRepository audit, SlotCapacityRepository capacities,
                             MessageTemplateRepository templates, Clock clock) {
        this.enabled = enabled;
        this.reservations = reservations;
        this.audit = audit;
        this.capacities = capacities;
        this.templates = templates;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!enabled || reservations.existsByBookingCode(DEMO_CODE)) {
            return;
        }
        seedTemplates();
        LocalDate today = LocalDate.now(clock.withZone(CAIRO));
        LocalDate tomorrow = today.plusDays(1);
        UUID lune = DemoIds.VENUE_LUNE;
        UUID cedar = DemoIds.VENUE_CEDAR;

        // --- Lune Rooftop, today -------------------------------------------------------------
        book(lune, today, SLOT1, 1, 4, "T4", ReservationSource.PUBLIC, null, ReservationStatus.CONFIRMED);
        book(lune, today, SLOT1, 2, 2, "R1", ReservationSource.DIRECT, null, ReservationStatus.CONFIRMED);
        book(lune, today, SLOT1, 3, 3, null, ReservationSource.PUBLIC, null, ReservationStatus.REQUESTED);
        book(lune, today, SLOT1, 4, 2, null, ReservationSource.PUBLIC, null, ReservationStatus.REQUESTED);
        book(lune, today, SLOT1, 5, 5, "T8", ReservationSource.PUBLIC, new int[] {3, 2}, ReservationStatus.CONFIRMED, ReservationStatus.ARRIVED);
        book(lune, today, SLOT1, 6, 2, "T1", ReservationSource.DIRECT, new int[] {1, 1}, ReservationStatus.CONFIRMED, ReservationStatus.ARRIVED, ReservationStatus.COMPLETED);
        book(lune, today, SLOT1, 7, 2, null, ReservationSource.PUBLIC, null, ReservationStatus.REQUESTED, ReservationStatus.CANCELLED);
        book(lune, today, SLOT1, 8, 2, "T2", ReservationSource.DIRECT, null, ReservationStatus.CONFIRMED, ReservationStatus.NO_SHOW);
        book(lune, today, SLOT1, 9, 6, null, ReservationSource.PUBLIC, null, ReservationStatus.REQUESTED, ReservationStatus.DECLINED);
        book(lune, today, SLOT1, 10, 3, "R3", ReservationSource.WALK_IN, new int[] {2, 1}, ReservationStatus.ARRIVED);
        book(lune, today, SLOT2, 11, 4, "T5", ReservationSource.PUBLIC, null, ReservationStatus.CONFIRMED);
        book(lune, today, SLOT2, 12, 2, null, ReservationSource.PUBLIC, null, ReservationStatus.REQUESTED);
        book(lune, today, SLOT2, 13, 6, "T10", ReservationSource.PUBLIC, null, ReservationStatus.CONFIRMED);
        book(lune, today, BRUNCH, 14, 3, "T6", ReservationSource.DIRECT, new int[] {2, 1}, ReservationStatus.CONFIRMED, ReservationStatus.ARRIVED, ReservationStatus.COMPLETED);
        book(lune, today, BRUNCH, 15, 2, "R2", ReservationSource.PUBLIC, new int[] {0, 2}, ReservationStatus.CONFIRMED, ReservationStatus.ARRIVED, ReservationStatus.COMPLETED);
        book(lune, today, SLOT1, 20, 4, null, ReservationSource.PUBLIC, null, ReservationStatus.REQUESTED, ReservationStatus.DECLINED);

        // --- Lune Rooftop, tomorrow ----------------------------------------------------------
        Reservation fixed = book(lune, tomorrow, SLOT1, 2, 2, "R4", ReservationSource.PUBLIC, null, ReservationStatus.CONFIRMED);
        book(lune, tomorrow, SLOT1, 16, 2, null, ReservationSource.PUBLIC, null, ReservationStatus.REQUESTED);
        book(lune, tomorrow, SLOT1, 17, 4, "T7", ReservationSource.DIRECT, null, ReservationStatus.CONFIRMED);
        book(lune, tomorrow, SLOT2, 18, 2, null, ReservationSource.PUBLIC, null, ReservationStatus.REQUESTED);
        book(lune, tomorrow, SLOT2, 19, 5, "T9", ReservationSource.PUBLIC, null, ReservationStatus.CONFIRMED);
        book(lune, tomorrow, BRUNCH, 21, 3, null, ReservationSource.PUBLIC, null, ReservationStatus.REQUESTED);
        book(lune, tomorrow, BRUNCH, 22, 2, "R5", ReservationSource.DIRECT, null, ReservationStatus.CONFIRMED);

        // --- Cedar House, today and tomorrow -------------------------------------------------
        book(cedar, today, SLOT1, 23, 4, "D3", ReservationSource.PUBLIC, null, ReservationStatus.CONFIRMED);
        book(cedar, today, SLOT1, 24, 2, null, ReservationSource.PUBLIC, null, ReservationStatus.REQUESTED);
        book(cedar, today, SLOT1, 25, 6, "D9", ReservationSource.DIRECT, new int[] {3, 3}, ReservationStatus.CONFIRMED, ReservationStatus.ARRIVED);
        book(cedar, today, SLOT2, 26, 2, "G2", ReservationSource.WALK_IN, new int[] {1, 1}, ReservationStatus.ARRIVED);
        book(cedar, tomorrow, SLOT1, 27, 4, "D4", ReservationSource.PUBLIC, null, ReservationStatus.CONFIRMED);
        book(cedar, tomorrow, SLOT1, 28, 2, null, ReservationSource.PUBLIC, null, ReservationStatus.REQUESTED);
        book(cedar, tomorrow, BRUNCH, 29, 3, "G3", ReservationSource.DIRECT, null, ReservationStatus.CONFIRMED);
        book(cedar, tomorrow, SLOT2, 30, 2, null, ReservationSource.PUBLIC, null, ReservationStatus.REQUESTED);

        capacities.saveAll(capacityRows.values());
        log.info("Seeded {} demo reservations (today {} and tomorrow), demo booking code {}",
                reservations.count(), today, fixed.getBookingCode());
    }

    /**
     * Creates one reservation in {@code steps[0]} and walks it through the remaining statuses,
     * recording an audit entry for each step and the covers it ends up holding.
     */
    private Reservation book(UUID venueId, LocalDate date, SlotDef slot, int guest, int party, String tableLabel,
                             ReservationSource source, int[] attendance, ReservationStatus... steps) {
        Instant start = date.atTime(slot.start()).atZone(CAIRO).toInstant();
        Instant end = (slot.end().isAfter(slot.start()) ? date : date.plusDays(1)).atTime(slot.end()).atZone(CAIRO).toInstant();
        UUID slotId = DemoIds.slot(venueId, slot.name());
        String venueName = venueId.equals(DemoIds.VENUE_LUNE) ? "Lune Rooftop" : "Cedar House";
        boolean fixedCode = guest == 2 && date.isAfter(LocalDate.now(clock.withZone(CAIRO)));
        String code = fixedCode ? DEMO_CODE : BookingCodes.next();

        Reservation.Draft draft = new Reservation.Draft(DemoIds.derived("reservation", venueId, date, slot.name(), guest),
                ORG, venueId, venueName, slotId, slot.name(), date, start, end, start, DemoIds.guest(guest),
                DemoGuests.name(guest), DemoGuests.phone(guest), DemoGuests.email(guest), DemoGuests.vip(guest),
                party, source, code, guest == 1 ? "Anniversary dinner, a quiet table please" : null,
                source == ReservationSource.PUBLIC ? null : DemoIds.ADMIN);
        Instant now = clock.instant();
        Reservation r = Reservation.open(draft, steps[0], now);
        java.util.List<AuditEvent> trail = new java.util.ArrayList<>();
        auditStep(trail, r, null, steps[0], source == ReservationSource.PUBLIC ? "PUBLIC" : "STAFF", sourceReason(source));
        if (tableLabel != null) {
            r.assignTable(DemoIds.table(venueId, tableLabel), tableLabel);
        }
        if (attendance != null && steps[0] == ReservationStatus.ARRIVED) {
            r.recordAttendance(attendance[0], attendance[1]);
        }
        for (int i = 1; i < steps.length; i++) {
            if (steps[i] == ReservationStatus.ARRIVED && attendance != null) {
                r.recordAttendance(attendance[0], attendance[1]);
            }
            String reason = switch (steps[i]) {
                case CONFIRMED -> "approved";
                case DECLINED -> guest == 20 ? "Automatic: guest is blacklisted (BR-06)" : "Fully booked for a party of this size";
                case CANCELLED -> "cancelled by guest";
                case NO_SHOW -> "no-show";
                case COMPLETED -> "table released";
                default -> "arrived";
            };
            ReservationStatus from = r.moveTo(steps[i], reason, now);
            auditStep(trail, r, from, steps[i], steps[i] == ReservationStatus.CANCELLED ? "PUBLIC"
                    : guest == 20 ? "SYSTEM" : "STAFF", reason);
        }
        reservations.saveAndFlush(r); // the reservation row first: audit rows reference it
        trail.forEach(e -> audit.save(ReservationAuditEntry.from(e, null)));

        SlotCapacity.Key key = new SlotCapacity.Key(venueId, slotId, date);
        int capacity = venueId.equals(DemoIds.VENUE_LUNE) ? 90 : 70;
        capacityRows.computeIfAbsent(key, k -> new SlotCapacity(venueId, slotId, date, ORG, capacity))
                .apply(null, 0, r.getStatus(), r.coversHeld(), now);
        return r;
    }

    private void auditStep(java.util.List<AuditEvent> trail, Reservation r, ReservationStatus from, ReservationStatus to,
                           String actorType, String reason) {
        UUID actor = "STAFF".equals(actorType) ? DemoIds.AGENT_NOUR : null;
        trail.add(new AuditEvent(ORG, "Reservation", r.getId(), actor, actorType,
                from == null ? null : from.name(), to.name(), reason, clock.instant()));
    }

    private static String sourceReason(ReservationSource source) {
        return switch (source) {
            case PUBLIC -> "public request";
            case DIRECT -> "direct booking";
            case WALK_IN -> "walk-in";
        };
    }

    private void seedTemplates() {
        template("Fully booked", "{{venueName}}: about your booking on {{date}}",
                "Dear {{guestName}},\n\nWe are very sorry: an issue on our side means we can no longer host your party of "
                        + "{{partySize}} on {{date}} at {{time}} (booking {{bookingCode}}).\n\nWe would love to welcome you "
                        + "another evening. Reply to this email and we will find you a table.\n\n{{venueName}}");
        template("Private event", "{{venueName}}: your booking on {{date}}",
                "Dear {{guestName}},\n\n{{venueName}} has been booked for a private event on {{date}}, so we have to cancel "
                        + "your reservation {{bookingCode}}. Please accept our apologies.\n\n{{venueName}}");
        template("Weather (outdoor)", "{{venueName}}: weather update for {{date}}",
                "Dear {{guestName}},\n\nBecause of the weather forecast we are closing our outdoor area on {{date}} and "
                        + "have to cancel your booking {{bookingCode}}. We hope to see you soon.\n\n{{venueName}}");
        template("At guest's request", "{{venueName}}: cancellation confirmed",
                "Dear {{guestName}},\n\nAs you asked, your booking {{bookingCode}} for {{date}} at {{time}} is cancelled."
                        + "\n\n{{venueName}}");
    }

    private void template(String title, String subject, String body) {
        templates.save(new MessageTemplate(ORG, null, title, subject, body).withFixedId(DemoIds.derived("template", title)));
    }
}
