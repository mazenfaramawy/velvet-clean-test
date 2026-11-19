package com.werkhaus.velvet.reservation.service;

import com.werkhaus.velvet.common.audit.LogExecutionTime;
import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.BusinessRuleException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.reservation.client.GuestClient;
import com.werkhaus.velvet.reservation.client.VenueClient;
import com.werkhaus.velvet.reservation.client.VenueClient.Snapshot;
import com.werkhaus.velvet.reservation.client.VenueClient.Table;
import com.werkhaus.velvet.reservation.domain.BookingCodes;
import com.werkhaus.velvet.reservation.domain.Reservation;
import com.werkhaus.velvet.reservation.domain.ReservationStatus;
import com.werkhaus.velvet.reservation.notification.ReservationEvent;
import com.werkhaus.velvet.reservation.repository.ReservationRepository;
import com.werkhaus.velvet.reservation.rules.ReservationRules;
import com.werkhaus.velvet.reservation.service.ReservationStore.TableChoice;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Everything that happens to a reservation after it exists. Each action validates (and calls other
 * services) first, then changes state in one transaction via {@link ReservationStore}.
 */
@Service
public class LifecycleService {

    private final ReservationAccess access;
    private final ReservationStore store;
    private final ReservationRepository reservations;
    private final VenueClient venues;
    private final GuestClient guests;
    private final TemplateService templates;
    private final Clock clock;

    public LifecycleService(ReservationAccess access, ReservationStore store, ReservationRepository reservations,
                            VenueClient venues, GuestClient guests, TemplateService templates, Clock clock) {
        this.access = access;
        this.store = store;
        this.reservations = reservations;
        this.venues = venues;
        this.guests = guests;
        this.templates = templates;
        this.clock = clock;
    }

    public record NoShowOutcome(Reservation reservation, boolean guestAutoBlacklisted) {
    }

    /** REQUESTED → CONFIRMED on a chosen table: table free (BR-03), fits (BR-04), guest not blacklisted (BR-06). */
    @LogExecutionTime("reservation.approve")
    public Reservation approve(UUID id, UUID tableId) {
        Reservation r = access.load(id);
        r.getStatus().requireTransitionTo(ReservationStatus.CONFIRMED); // BR-07
        Snapshot snap = venues.snapshot(r.getVenueId(), r.getServiceDate());
        Table table = ReservationRules.requireTable(snap, tableId);
        ReservationRules.requireFits(table, r.getPartySize());
        if (guests.get(r.getGuestId()).blacklisted()) {
            throw new BusinessRuleException(ErrorCode.BR_06, "This guest has been blacklisted since requesting; decline instead");
        }
        return store.transition(r.getOrganizationId(), id, ReservationStatus.CONFIRMED, "approved",
                new TableChoice(table.id(), table.label()), null, null,
                ReservationEvent.of(ReservationEvent.Kind.CONFIRMED, id), capacity(snap, r)).value();
    }

    /** REQUESTED → DECLINED (BR-07); the pending covers are released. */
    public Reservation decline(UUID id, String reason) {
        Reservation r = access.load(id);
        r.getStatus().requireTransitionTo(ReservationStatus.DECLINED);
        return store.transition(r.getOrganizationId(), id, ReservationStatus.DECLINED, reason, null, null, null,
                ReservationEvent.of(ReservationEvent.Kind.DECLINED, id), 0).value();
    }

    /**
     * CONFIRMED → ARRIVED with the attendance that actually arrived (BR-10). More than booked is
     * allowed (the host's call) and noted in the audit trail; covers reflect the real head count.
     */
    public Reservation checkIn(UUID id, int attendedMale, int attendedFemale, UUID tableId) {
        Reservation r = access.load(id);
        r.getStatus().requireTransitionTo(ReservationStatus.ARRIVED);
        int attended = ReservationRules.requireAttendance(attendedMale, attendedFemale);
        TableChoice table = null;
        if (tableId != null && !tableId.equals(r.getTableId())) {
            Table t = ReservationRules.requireTable(venues.snapshot(r.getVenueId(), r.getServiceDate()), tableId);
            ReservationRules.requireFits(t, r.getPartySize());
            table = new TableChoice(t.id(), t.label());
        }
        guests.count(r.getGuestId(), new GuestClient.CounterEvent(id, "VISIT"));
        return store.transition(r.getOrganizationId(), id, ReservationStatus.ARRIVED,
                ReservationRules.arrivalNote(attended, r.getPartySize()), table,
                attendedMale, attendedFemale, null, 0).value();
    }

    /** CONFIRMED → NO_SHOW once the grace period has passed (BR-08); may auto-blacklist (BR-09). */
    public NoShowOutcome noShow(UUID id) {
        Reservation r = access.load(id);
        r.getStatus().requireTransitionTo(ReservationStatus.NO_SHOW);
        Snapshot snap = venues.snapshot(r.getVenueId(), r.getServiceDate());
        ReservationRules.requireNoShowDue(r.getArrivalAt(), snap.noShowGraceMinutes(), clock.instant());
        GuestClient.Counted counted = guests.count(r.getGuestId(), new GuestClient.CounterEvent(id, "NO_SHOW"));
        String reason = counted.autoBlacklisted()
                ? "no-show; guest auto-blacklisted after " + counted.guest().noShowCount() + " no-shows (BR-09)"
                : "no-show";
        Reservation updated = store.transition(r.getOrganizationId(), id, ReservationStatus.NO_SHOW, reason, null, null, null,
                null, 0).value();
        return new NoShowOutcome(updated, counted.autoBlacklisted());
    }

    /** ARRIVED → COMPLETED: the table is free again for this slot. */
    public Reservation complete(UUID id) {
        Reservation r = access.load(id);
        r.getStatus().requireTransitionTo(ReservationStatus.COMPLETED);
        return store.transition(r.getOrganizationId(), id, ReservationStatus.COMPLETED, "table released", null, null, null,
                null, 0).value();
    }

    /**
     * Staff cancellation with an admin-written message (agents never type free text). Agents only
     * before the slot starts; admins at any time. The rendered message is emailed to the guest.
     */
    public Reservation cancelByStaff(UUID id, UUID templateId) {
        Reservation r = access.load(id);
        r.getStatus().requireTransitionTo(ReservationStatus.CANCELLED);
        ReservationRules.requireCancellableBeforeStart(r.getSlotStartsAt(), clock.instant(), access.isAdmin());
        TemplateService.Rendered message = templates.render(templateId, r, null);
        return store.transition(r.getOrganizationId(), id, ReservationStatus.CANCELLED,
                "cancelled by venue: " + message.template().getTitle(), null, null, null,
                new ReservationEvent(ReservationEvent.Kind.CANCELLED_BY_VENUE, id, message.subject(), message.body()), 0).value();
    }

    public TemplateService.Rendered previewCancellation(UUID id, UUID templateId) {
        return templates.render(templateId, access.load(id), null);
    }

    /** The guest cancels with booking code + phone, before the slot starts. Mismatches are 404 (no probing). */
    public Reservation cancelByGuest(String bookingCode, String phone) {
        Reservation r = findByCodeAndPhone(bookingCode, phone);
        r.getStatus().requireTransitionTo(ReservationStatus.CANCELLED);
        ReservationRules.requireCancellableBeforeStart(r.getSlotStartsAt(), clock.instant(), false);
        return store.transition(r.getOrganizationId(), r.getId(), ReservationStatus.CANCELLED, "cancelled by guest",
                null, null, null, ReservationEvent.of(ReservationEvent.Kind.CANCELLED_BY_GUEST, r.getId()), 0).value();
    }

    public Reservation findByCodeAndPhone(String bookingCode, String phone) {
        Reservation r = reservations.findByBookingCode(BookingCodes.normalize(bookingCode))
                .orElseThrow(LifecycleService::notFoundForGuest);
        if (!samePhone(r.getGuestPhone(), phone)) {
            throw notFoundForGuest();
        }
        return r;
    }

    /** Move a reservation to another table (BR-03, BR-04). */
    public Reservation assignTable(UUID id, UUID tableId) {
        Reservation r = access.load(id);
        Table t = ReservationRules.requireTable(venues.snapshot(r.getVenueId(), r.getServiceDate()), tableId);
        ReservationRules.requireFits(t, r.getPartySize());
        return store.assignTable(r.getOrganizationId(), id, new TableChoice(t.id(), t.label())).value();
    }

    public Reservation updateDetails(UUID id, String staffNote, LocalTime arrivalTime) {
        Reservation r = access.load(id);
        Instant arrival = null;
        if (arrivalTime != null) {
            Snapshot snap = venues.snapshot(r.getVenueId(), r.getServiceDate());
            VenueClient.Slot window = new VenueClient.Slot(r.getSlotId(), r.getSlotName(), null, null,
                    r.getSlotStartsAt(), r.getSlotEndsAt(), 0);
            arrival = BookingService.arrivalOn(r.getServiceDate(), arrivalTime, window, ZoneId.of(snap.timezone()));
            ReservationRules.requireArrivalInSlot(arrival, window);
        }
        return store.updateDetails(r.getOrganizationId(), id, staffNote, arrival);
    }

    /** Current capacity of the reservation's slot (0 = slot no longer offered: keep the stored value). */
    private static int capacity(Snapshot snap, Reservation r) {
        return snap.slot(r.getSlotId()).map(VenueClient.Slot::capacity).orElse(0);
    }

    /** Compare by trailing digits: "0100 111 2233" matches "+201001112233". At least 8 digits. */
    static boolean samePhone(String storedE164, String typed) {
        if (typed == null) {
            return false;
        }
        String digits = typed.replaceAll("\\D", "").replaceFirst("^0+", "");
        return digits.length() >= 8 && storedE164.replaceAll("\\D", "").endsWith(digits);
    }

    private static ApiException notFoundForGuest() {
        return new ApiException(ErrorCode.NOT_FOUND, "No booking matches this code and phone number",
                Map.of("bookingCode", "not found"));
    }
}
