package com.werkhaus.velvet.reservation.service;

import com.werkhaus.velvet.common.audit.LogExecutionTime;
import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.BusinessRuleException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.common.service.ServiceCallContext;
import com.werkhaus.velvet.reservation.client.GuestClient;
import com.werkhaus.velvet.reservation.client.VenueClient;
import com.werkhaus.velvet.reservation.client.VenueClient.Slot;
import com.werkhaus.velvet.reservation.client.VenueClient.Snapshot;
import com.werkhaus.velvet.reservation.client.VenueClient.Table;
import com.werkhaus.velvet.reservation.domain.BookingCodes;
import com.werkhaus.velvet.reservation.domain.Reservation;
import com.werkhaus.velvet.reservation.domain.ReservationSource;
import com.werkhaus.velvet.reservation.domain.ReservationStatus;
import com.werkhaus.velvet.reservation.domain.SlotCapacity;
import com.werkhaus.velvet.reservation.notification.ReservationEvent;
import com.werkhaus.velvet.reservation.repository.ReservationRepository;
import com.werkhaus.velvet.reservation.repository.SlotCapacityRepository;
import com.werkhaus.velvet.reservation.rules.ReservationRules;
import com.werkhaus.velvet.reservation.service.ReservationStore.TableChoice;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * How reservations begin: a guest's public request, a staff direct booking, or a walk-in.
 * Pattern for each: (1) remote reads + validation, (2) one local transaction in {@link ReservationStore}.
 */
@Service
public class BookingService {

    private static final String BLACKLISTED_MESSAGE =
            "We can't accept this booking online. Please contact the venue directly.";

    private final VenueClient venues;
    private final GuestClient guests;
    private final ReservationStore store;
    private final ReservationRepository reservations;
    private final SlotCapacityRepository capacities;
    private final ReservationAccess access;
    private final Clock clock;

    public BookingService(VenueClient venues, GuestClient guests, ReservationStore store, ReservationRepository reservations,
                          SlotCapacityRepository capacities, ReservationAccess access, Clock clock) {
        this.venues = venues;
        this.guests = guests;
        this.store = store;
        this.reservations = reservations;
        this.capacities = capacities;
        this.access = access;
        this.clock = clock;
    }

    public record GuestDetails(String fullName, String phone, String email) {
    }

    // --- public request ----------------------------------------------------------------------------

    /**
     * A guest asks for a table. Becomes REQUESTED (pending covers held); a high-caliber guest is
     * confirmed straight away when there is room and a suitable table is free; a blacklisted guest
     * is declined automatically (BR-06).
     */
    @LogExecutionTime("booking.publicRequest")
    public Reservation publicRequest(String orgSlug, String venueSlug, LocalDate date, UUID slotId, int partySize,
                                     GuestDetails guest, String note) {
        Instant now = clock.instant();
        VenueClient.PublicVenue venue = venues.publicVenue(orgSlug, venueSlug);
        UUID org = venue.organizationId();
        Snapshot snap = ServiceCallContext.call(org, () -> venues.snapshot(venue.id(), date));

        ReservationRules.requireBookableDate(date, snap.today(), snap.bookingWindowDays());
        Slot slot = ReservationRules.requireSlot(snap, slotId);
        ReservationRules.requireNotStarted(slot, now);
        requireSeatable(snap, partySize);

        GuestClient.Guest g = ServiceCallContext.call(org, () ->
                guests.findOrCreate(new GuestClient.FindOrCreate(org, guest.fullName(), guest.phone(), guest.email()))).guest();
        Reservation.Draft draft = draft(org, snap, slot, date, slot.startsAt(), g, partySize, ReservationSource.PUBLIC, note, null);

        if (g.blacklisted()) {
            store.openAutoDeclined(draft, "Automatic: guest is blacklisted (BR-06)");
            throw new BusinessRuleException(ErrorCode.BR_06, BLACKLISTED_MESSAGE);
        }
        if (g.highCaliber() && snap.autoConfirmHighCaliber()) {
            Optional<TableChoice> table = bestFreeTable(snap, slot, date, partySize);
            if (table.isPresent()) {
                try {
                    return store.open(draft, ReservationStatus.CONFIRMED, partySize, slot.capacity(), table.get(),
                            "Automatic: high-caliber guest", null, null, ReservationEvent.Kind.CONFIRMED).value();
                } catch (BusinessRuleException e) {
                    if (e.errorCode() != ErrorCode.BR_03) {
                        throw e;
                    }
                    // someone took that table a moment ago: leave it as a request for an agent
                }
            }
        }
        return store.open(draft, ReservationStatus.REQUESTED, partySize, slot.capacity(), null, null, null, null,
                ReservationEvent.Kind.REQUEST_RECEIVED).value();
    }

    // --- direct booking ----------------------------------------------------------------------------

    /** Staff take a booking by phone / DM: confirmed immediately. */
    @LogExecutionTime("booking.direct")
    public Reservation directBooking(UUID venueId, LocalDate date, UUID slotId, int partySize, GuestDetails guest,
                                     UUID tableId, LocalTime arrivalTime, String note) {
        UUID org = access.organizationId();
        Instant now = clock.instant();
        Snapshot snap = venues.snapshot(venueId, date);
        ReservationRules.requireBookableDate(date, snap.today(), snap.bookingWindowDays());
        Slot slot = ReservationRules.requireSlot(snap, slotId);
        ReservationRules.requireNotEnded(slot, now);
        Instant arrival = arrivalTime == null ? slot.startsAt() : arrivalOn(date, arrivalTime, slot, ZoneId.of(snap.timezone()));
        ReservationRules.requireArrivalInSlot(arrival, slot);
        TableChoice table = table(snap, tableId, partySize);

        GuestClient.Guest g = guests.findOrCreate(new GuestClient.FindOrCreate(org, guest.fullName(), guest.phone(), guest.email())).guest();
        if (g.blacklisted()) {
            throw new BusinessRuleException(ErrorCode.BR_06, "This guest is blacklisted");
        }
        Reservation.Draft draft = draft(org, snap, slot, date, arrival, g, partySize, ReservationSource.DIRECT, note, access.userId());
        return store.open(draft, ReservationStatus.CONFIRMED, partySize, slot.capacity(), table, null, null, null,
                ReservationEvent.Kind.CONFIRMED).value();
    }

    // --- walk-in ------------------------------------------------------------------------------------

    /**
     * A party seated at the door: ARRIVED immediately, with attendance (BR-10). Placed in the given
     * slot, or the slot running now (including last night's slot if it runs past midnight), or the
     * next slot today.
     */
    @LogExecutionTime("booking.walkIn")
    public Reservation walkIn(UUID venueId, UUID slotId, int partySize, int attendedMale, int attendedFemale,
                              GuestDetails guest, UUID tableId) {
        UUID org = access.organizationId();
        Instant now = clock.instant();
        int attended = ReservationRules.requireAttendance(attendedMale, attendedFemale, partySize);

        Snapshot today = venues.snapshot(venueId, LocalDate.now(clock.withZone(ZoneOffset.UTC)));
        if (!today.date().equals(today.today())) {
            today = venues.snapshot(venueId, today.today());
        }
        Snapshot snap = today;
        Slot slot;
        if (slotId != null) {
            slot = ReservationRules.requireSlot(snap, slotId);
            ReservationRules.requireNotEnded(slot, now);
        } else {
            Snapshot yesterday = venues.snapshot(venueId, today.today().minusDays(1));
            Optional<Slot> late = yesterday.closed() ? Optional.empty()
                    : yesterday.slots().stream().filter(s -> !now.isBefore(s.startsAt()) && now.isBefore(s.endsAt())).findFirst();
            if (late.isPresent()) {
                snap = yesterday;
                slot = late.get();
            } else {
                slot = currentOrNextSlot(snap, now).orElseThrow(() -> new BusinessRuleException(ErrorCode.BR_01,
                        "No slot is running or still to come today; choose a slot", Map.of("slotId", "required")));
            }
        }
        TableChoice table = table(snap, tableId, partySize);
        // read-only capacity pre-check, so the guest's visit isn't counted for a walk-in we must refuse
        capacities.findById(new SlotCapacity.Key(venueId, slot.id(), snap.date()))
                .ifPresent(c -> { c.refreshCapacity(slot.capacity()); c.requireRoomFor(attended); });

        GuestClient.Guest g = guests.findOrCreate(new GuestClient.FindOrCreate(org, guest.fullName(), guest.phone(), guest.email())).guest();
        if (g.blacklisted()) {
            throw new BusinessRuleException(ErrorCode.BR_06, "This guest is blacklisted");
        }
        Reservation.Draft draft = draft(org, snap, slot, snap.date(), now.isAfter(slot.startsAt()) ? now : slot.startsAt(),
                g, partySize, ReservationSource.WALK_IN, null, access.userId());
        guests.count(g.id(), new GuestClient.CounterEvent(draft.id(), "VISIT")); // idempotent per reservation
        return store.open(draft, ReservationStatus.ARRIVED, attended, slot.capacity(), table, null,
                attendedMale, attendedFemale, null).value();
    }

    // --- helpers -------------------------------------------------------------------------------------

    private Reservation.Draft draft(UUID org, Snapshot snap, Slot slot, LocalDate date, Instant arrival, GuestClient.Guest g,
                                    int partySize, ReservationSource source, String note, UUID createdBy) {
        return new Reservation.Draft(UUID.randomUUID(), org, snap.venueId(), snap.name(), slot.id(), slot.name(), date,
                slot.startsAt(), slot.endsAt(), arrival, g.id(), g.fullName(), g.phone(), g.email(), g.highCaliber(),
                partySize, source, newBookingCode(), note == null || note.isBlank() ? null : note.trim(), createdBy);
    }

    private String newBookingCode() {
        String code;
        do {
            code = BookingCodes.next();
        } while (reservations.existsByBookingCode(code));
        return code;
    }

    /** A party larger than every table can't be booked online (staff can still arrange it). */
    private static void requireSeatable(Snapshot snap, int partySize) {
        int largest = snap.tables().stream().mapToInt(Table::maxSeats).max().orElse(0);
        if (partySize > largest) {
            throw new BusinessRuleException(ErrorCode.BR_04,
                    "For parties larger than " + largest + ", please contact the venue",
                    Map.of("partySize", "at most " + largest + " online"));
        }
    }

    private static TableChoice table(Snapshot snap, UUID tableId, int partySize) {
        if (tableId == null) {
            return null;
        }
        Table t = ReservationRules.requireTable(snap, tableId);
        ReservationRules.requireFits(t, partySize);
        return new TableChoice(t.id(), t.label());
    }

    /** Smallest free table that fits the party (keeps big tables for big parties). */
    Optional<TableChoice> bestFreeTable(Snapshot snap, Slot slot, LocalDate date, int partySize) {
        Set<UUID> held = new HashSet<>(reservations.heldTables(snap.venueId(), slot.id(), date, ReservationStatus.HOLDING_TABLE, null));
        return snap.tables().stream()
                .filter(t -> t.fits(partySize) && !held.contains(t.id()))
                .min(Comparator.comparingInt(Table::maxSeats).thenComparing(Table::label))
                .map(t -> new TableChoice(t.id(), t.label()));
    }

    private static Optional<Slot> currentOrNextSlot(Snapshot snap, Instant now) {
        if (snap.closed()) {
            return Optional.empty();
        }
        return snap.slots().stream()
                .filter(s -> now.isBefore(s.endsAt()))
                .min(Comparator.comparing(Slot::startsAt));
    }

    /** "21:30" on a slot's service date; times before the slot start belong to the next day (after midnight). */
    static Instant arrivalOn(LocalDate date, LocalTime time, Slot slot, ZoneId zone) {
        Instant candidate = date.atTime(time).atZone(zone).toInstant();
        if (candidate.isBefore(slot.startsAt())) {
            candidate = date.plusDays(1).atTime(time).atZone(zone).toInstant();
        }
        return candidate;
    }

    static ApiException tooLarge() {
        return new ApiException(ErrorCode.VALIDATION_FAILED, null, Map.of("partySize", "too large"));
    }
}
