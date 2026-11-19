package com.werkhaus.velvet.reservation.service;

import com.werkhaus.velvet.common.audit.LogExecutionTime;
import com.werkhaus.velvet.common.service.ServiceCallContext;
import com.werkhaus.velvet.reservation.client.VenueClient;
import com.werkhaus.velvet.reservation.client.VenueClient.Slot;
import com.werkhaus.velvet.reservation.client.VenueClient.Snapshot;
import com.werkhaus.velvet.reservation.client.VenueClient.Table;
import com.werkhaus.velvet.reservation.domain.Reservation;
import com.werkhaus.velvet.reservation.domain.ReservationSource;
import com.werkhaus.velvet.reservation.domain.ReservationStatus;
import com.werkhaus.velvet.reservation.domain.SlotCapacity;
import com.werkhaus.velvet.reservation.repository.ReservationRepository;
import com.werkhaus.velvet.reservation.repository.SlotCapacityRepository;
import com.werkhaus.velvet.reservation.rules.ReservationRules;
import com.werkhaus.velvet.common.security.CurrentUser;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/** "Can I book?" for guests, "who sits where?" for hosts, and the live counters. */
@Service
public class AvailabilityService {

    private final VenueClient venues;
    private final SlotCapacityRepository capacities;
    private final ReservationRepository reservations;
    private final CurrentUser currentUser;
    private final Clock clock;

    public AvailabilityService(VenueClient venues, SlotCapacityRepository capacities, ReservationRepository reservations,
                               CurrentUser currentUser, Clock clock) {
        this.venues = venues;
        this.capacities = capacities;
        this.reservations = reservations;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    public enum SlotState { AVAILABLE, FULL, STARTED }

    public record PublicSlot(Slot slot, SlotState state) {
    }

    public record PublicDay(LocalDate date, boolean closed, String closedReason, int maxPartySize, List<PublicSlot> slots) {
    }

    public enum TableState { FREE, REQUESTED, RESERVED, SEATED }

    public record TableView(Table table, TableState state, Reservation reservation) {
    }

    public record Counters(int capacity, int coversBooked, int coversPending, int coversConfirmed, int coversSeated,
                           int tablesTotal, int tablesReserved, int arrivedParties, int arrivedCovers, int walkIns,
                           int pendingRequests) {
    }

    public record SlotBoard(Snapshot snapshot, Slot slot, Counters counters, List<TableView> tables) {
    }

    /** Guests see only whether a slot can take their party; never the numbers. */
    @LogExecutionTime("availability.public")
    public PublicDay publicDay(String orgSlug, String venueSlug, LocalDate date, int partySize) {
        VenueClient.PublicVenue venue = venues.publicVenue(orgSlug, venueSlug);
        Snapshot snap = ServiceCallContext.call(venue.organizationId(), () -> venues.snapshot(venue.id(), date));
        ReservationRules.requireBookableDate(date, snap.today(), snap.bookingWindowDays());
        int maxParty = snap.tables().stream().mapToInt(Table::maxSeats).max().orElse(0);
        Map<UUID, SlotCapacity> used = byslot(venue.id(), date);
        Instant now = clock.instant();
        List<PublicSlot> slots = snap.slots().stream().map(s -> {
            if (!now.isBefore(s.startsAt())) {
                return new PublicSlot(s, SlotState.STARTED);
            }
            int taken = Optional.ofNullable(used.get(s.id())).map(SlotCapacity::total).orElse(0);
            boolean fits = partySize <= maxParty && taken + partySize <= s.capacity();
            return new PublicSlot(s, fits ? SlotState.AVAILABLE : SlotState.FULL);
        }).toList();
        return new PublicDay(date, snap.closed(), snap.closedReason(), maxParty, slots);
    }

    /** The host's board for one slot: counters + every table's state. */
    @LogExecutionTime("availability.board")
    public SlotBoard board(UUID venueId, LocalDate date, UUID slotId) {
        Snapshot snap = venues.snapshot(venueId, date);
        Slot slot = ReservationRules.requireSlot(snap, slotId);
        List<Reservation> inSlot = reservations.findByOrganizationIdAndVenueIdAndServiceDateAndSlotId(
                currentUser.organizationId(), venueId, date, slotId);
        Map<UUID, Reservation> byTable = inSlot.stream()
                .filter(r -> r.getTableId() != null && ReservationStatus.HOLDING_TABLE.contains(r.getStatus()))
                .collect(Collectors.toMap(Reservation::getTableId, Function.identity(), (a, b) -> a));
        List<TableView> tables = snap.tables().stream().map(t -> {
            Reservation r = byTable.get(t.id());
            TableState state = r == null ? TableState.FREE : switch (r.getStatus()) {
                case ARRIVED -> TableState.SEATED;
                case REQUESTED -> TableState.REQUESTED;
                default -> TableState.RESERVED;
            };
            return new TableView(t, state, r);
        }).toList();

        SlotCapacity cap = capacities.findById(new SlotCapacity.Key(venueId, slotId, date)).orElse(null);
        int pending = cap == null ? 0 : cap.getPending();
        int confirmed = cap == null ? 0 : cap.getConfirmed();
        int seated = cap == null ? 0 : cap.getSeated();
        List<Reservation> arrived = inSlot.stream()
                .filter(r -> r.getStatus() == ReservationStatus.ARRIVED || r.getStatus() == ReservationStatus.COMPLETED).toList();
        Counters counters = new Counters(slot.capacity(), pending + confirmed + seated, pending, confirmed, seated,
                snap.tables().size(), byTable.size(),
                arrived.size(), arrived.stream().mapToInt(Reservation::attended).sum(),
                (int) arrived.stream().filter(r -> r.getSource() == ReservationSource.WALK_IN).count(),
                (int) inSlot.stream().filter(r -> r.getStatus() == ReservationStatus.REQUESTED).count());
        return new SlotBoard(snap, slot, counters, tables);
    }

    private Map<UUID, SlotCapacity> byslot(UUID venueId, LocalDate date) {
        return capacities.findByVenueIdAndServiceDate(venueId, date).stream()
                .collect(Collectors.toMap(SlotCapacity::getSlotId, Function.identity()));
    }
}
