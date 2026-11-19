package com.werkhaus.velvet.reservation.service;

import com.werkhaus.velvet.common.audit.AuditActor;
import com.werkhaus.velvet.common.audit.AuditEvent;
import com.werkhaus.velvet.common.audit.Audited;
import com.werkhaus.velvet.common.audit.AuditedResult;
import com.werkhaus.velvet.common.audit.LogExecutionTime;
import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.BusinessRuleException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.reservation.domain.Reservation;
import com.werkhaus.velvet.reservation.domain.ReservationStatus;
import com.werkhaus.velvet.reservation.domain.SlotCapacity;
import com.werkhaus.velvet.reservation.notification.ReservationEvent;
import com.werkhaus.velvet.reservation.repository.ReservationRepository;
import com.werkhaus.velvet.reservation.repository.SlotCapacityRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The only place reservations and capacity counters are written. Every method is one database
 * transaction that:
 * <ol>
 *   <li>locks the slot's capacity row when covers change (BR-02, serialized),</li>
 *   <li>applies the status change through the state machine,</li>
 *   <li>relies on the partial unique indexes for BR-03 / BR-13 under concurrency,</li>
 *   <li>returns audit events (persisted in the same transaction by the @Audited aspect),</li>
 *   <li>publishes a notification event, delivered only after commit.</li>
 * </ol>
 * Callers do every remote call (venue-service, guest-service) <i>before</i> calling in here,
 * so a downstream outage can never leave a half-saved booking.
 */
@Service
public class ReservationStore {

    private final ReservationRepository reservations;
    private final SlotCapacityRepository capacities;
    private final AuditActor actor;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public ReservationStore(ReservationRepository reservations, SlotCapacityRepository capacities, AuditActor actor,
                            ApplicationEventPublisher events, Clock clock) {
        this.reservations = reservations;
        this.capacities = capacities;
        this.actor = actor;
        this.events = events;
        this.clock = clock;
    }

    public record TableChoice(UUID id, String label) {
    }

    // --- creating --------------------------------------------------------------------------------

    /**
     * Opens a reservation in {@code initial} status, holding {@code covers} (party, or attendance for
     * walk-ins) in the slot. {@code autoConfirmReason} non-null = open as REQUESTED and immediately
     * confirm as SYSTEM (high-caliber guest), so the audit shows both steps.
     */
    @Audited
    @LogExecutionTime("reservation.open")
    @Transactional
    public AuditedResult<Reservation> open(Reservation.Draft draft, ReservationStatus initial, int covers,
                                           int slotCapacity, TableChoice table, String autoConfirmReason,
                                           Integer attendedMale, Integer attendedFemale, ReservationEvent.Kind notify) {
        Instant now = clock.instant();
        SlotCapacity capacity = lockCapacity(draft.organizationId(), draft.venueId(), draft.slotId(), draft.serviceDate(), slotCapacity);
        capacity.requireRoomFor(covers);

        ReservationStatus opening = autoConfirmReason != null ? ReservationStatus.REQUESTED : initial;
        if (ReservationStatus.ACTIVE_FOR_PHONE.contains(opening)
                && reservations.phoneHasActive(draft.venueId(), draft.slotId(), draft.serviceDate(), draft.guestPhone(),
                ReservationStatus.ACTIVE_FOR_PHONE)) {
            throw br13();
        }
        if (table != null) {
            requireTableFree(draft, table.id(), null);
        }

        Reservation r = Reservation.open(draft, opening, now);
        if (table != null) {
            r.assignTable(table.id(), table.label());
        }
        List<AuditEvent> audit = new ArrayList<>();
        audit.add(actor.event(r.getOrganizationId(), "Reservation", r.getId(), null, opening.name(), sourceReason(r)));
        if (autoConfirmReason != null) {
            r.moveTo(ReservationStatus.CONFIRMED, autoConfirmReason, now);
            audit.add(actor.systemEvent(r.getOrganizationId(), "Reservation", r.getId(),
                    ReservationStatus.REQUESTED.name(), ReservationStatus.CONFIRMED.name(), autoConfirmReason));
        }
        if (attendedMale != null && attendedFemale != null) {
            r.recordAttendance(attendedMale, attendedFemale); // walk-in: attendance is known at the door
        }
        save(r);
        capacity.apply(null, 0, r.getStatus(), r.coversHeld(), now);
        if (notify != null) {
            events.publishEvent(ReservationEvent.of(notify, r.getId()));
        }
        return new AuditedResult<>(r, audit);
    }

    /**
     * BR-06: a blacklisted guest's request is recorded and declined at once (as SYSTEM), in its own
     * transaction so it is kept even though the caller then answers 403. It holds no covers.
     */
    @Audited
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AuditedResult<Reservation> openAutoDeclined(Reservation.Draft draft, String reason) {
        Instant now = clock.instant();
        Reservation r = Reservation.open(draft, ReservationStatus.REQUESTED, now);
        r.moveTo(ReservationStatus.DECLINED, reason, now);
        save(r);
        return AuditedResult.of(r,
                actor.event(r.getOrganizationId(), "Reservation", r.getId(), null, ReservationStatus.REQUESTED.name(), "public request"),
                actor.systemEvent(r.getOrganizationId(), "Reservation", r.getId(), ReservationStatus.REQUESTED.name(),
                        ReservationStatus.DECLINED.name(), reason));
    }

    // --- status changes -------------------------------------------------------------------------

    /**
     * Generic status change. {@code newCovers} is what the reservation holds afterwards (e.g. the
     * actual attendance on check-in); covers move between the capacity buckets under the row lock.
     */
    @Audited
    @LogExecutionTime("reservation.transition")
    @Transactional
    public AuditedResult<Reservation> transition(UUID organizationId, UUID reservationId, ReservationStatus target,
                                                 String reason, TableChoice table, Integer attendedMale,
                                                 Integer attendedFemale, ReservationEvent notify, int slotCapacity) {
        Instant now = clock.instant();
        Reservation r = load(organizationId, reservationId);
        r.getStatus().requireTransitionTo(target); // fail fast before taking the lock
        SlotCapacity capacity = lockCapacity(organizationId, r.getVenueId(), r.getSlotId(), r.getServiceDate(), slotCapacity);

        int coversBefore = r.coversHeld();
        if (table != null) {
            requireTableFree(r, table.id(), r.getId());
            r.assignTable(table.id(), table.label());
        }
        if (attendedMale != null && attendedFemale != null) {
            r.recordAttendance(attendedMale, attendedFemale);
        }
        ReservationStatus from = r.moveTo(target, reason, now);
        save(r);
        capacity.apply(from, coversBefore, target, r.coversHeld(), now);
        if (notify != null) {
            events.publishEvent(notify);
        }
        return AuditedResult.of(r, actor.event(organizationId, "Reservation", r.getId(), from.name(), target.name(), reason));
    }

    /** Re-assigns (or first assigns) a table without changing status. BR-03 guarded by the index too. */
    @Audited
    @Transactional
    public AuditedResult<Reservation> assignTable(UUID organizationId, UUID reservationId, TableChoice table) {
        Reservation r = load(organizationId, reservationId);
        if (!ReservationStatus.HOLDING_TABLE.contains(r.getStatus())) {
            throw new ApiException(ErrorCode.INVALID_TRANSITION, "A " + r.getStatus() + " reservation holds no table");
        }
        String before = r.getTableLabel();
        requireTableFree(r, table.id(), r.getId());
        r.assignTable(table.id(), table.label());
        save(r);
        return AuditedResult.of(r, actor.event(organizationId, "Reservation", r.getId(), r.getStatus().name(),
                r.getStatus().name(), "table " + (before == null ? "-" : before) + " -> " + table.label()));
    }

    @Transactional
    public Reservation updateDetails(UUID organizationId, UUID reservationId, String staffNote, Instant arrivalAt) {
        Reservation r = load(organizationId, reservationId);
        if (staffNote != null) {
            r.updateStaffNote(staffNote.isBlank() ? null : staffNote.trim());
        }
        if (arrivalAt != null) {
            r.moveArrival(arrivalAt);
        }
        return save(r);
    }

    // --- helpers ---------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public Reservation load(UUID organizationId, UUID reservationId) {
        return reservations.findByIdAndOrganizationId(reservationId, organizationId)
                .orElseThrow(() -> ApiException.notFound("Reservation", reservationId));
    }

    private SlotCapacity lockCapacity(UUID org, UUID venue, UUID slot, java.time.LocalDate date, int capacity) {
        capacities.createIfAbsent(venue, slot, date, org, capacity, clock.instant());
        SlotCapacity row = capacities.lock(venue, slot, date).orElseThrow();
        if (capacity > 0) {
            row.refreshCapacity(capacity);
        }
        return row;
    }

    private void requireTableFree(Reservation.Draft d, UUID tableId, UUID except) {
        if (reservations.heldTables(d.venueId(), d.slotId(), d.serviceDate(), ReservationStatus.HOLDING_TABLE, except).contains(tableId)) {
            throw br03();
        }
    }

    private void requireTableFree(Reservation r, UUID tableId, UUID except) {
        if (reservations.heldTables(r.getVenueId(), r.getSlotId(), r.getServiceDate(), ReservationStatus.HOLDING_TABLE, except)
                .contains(tableId)) {
            throw br03();
        }
    }

    /** Flush now so index violations surface here and become the right business-rule error. */
    private Reservation save(Reservation r) {
        try {
            return reservations.saveAndFlush(r);
        } catch (DataIntegrityViolationException e) {
            String detail = String.valueOf(e.getMostSpecificCause().getMessage());
            if (detail.contains("uq_reservation_table_active")) {
                throw br03();
            }
            if (detail.contains("uq_reservation_phone_active")) {
                throw br13();
            }
            throw e;
        }
    }

    private static String sourceReason(Reservation r) {
        return switch (r.getSource()) {
            case PUBLIC -> "public request";
            case DIRECT -> "direct booking";
            case WALK_IN -> "walk-in";
        };
    }

    static BusinessRuleException br03() {
        return new BusinessRuleException(ErrorCode.BR_03, "Table already booked in this slot",
                Map.of("tableId", "already booked in this slot"));
    }

    static BusinessRuleException br13() {
        return new BusinessRuleException(ErrorCode.BR_13,
                "This phone number already has a booking for this time. Pick another time or contact the venue.",
                Map.of("phone", "already has an active booking in this slot"));
    }
}
