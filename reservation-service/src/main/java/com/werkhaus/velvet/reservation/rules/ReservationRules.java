package com.werkhaus.velvet.reservation.rules;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.BusinessRuleException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.reservation.client.VenueClient.Slot;
import com.werkhaus.velvet.reservation.client.VenueClient.Snapshot;
import com.werkhaus.velvet.reservation.client.VenueClient.Table;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

/**
 * The business rules that need no database: each method checks one BR and throws its code.
 * Pure functions of their inputs (time is passed in), so every rule is unit-tested directly.
 * BR-02, BR-03 and BR-13 are additionally enforced in the database (row lock, unique indexes).
 */
public final class ReservationRules {

    private ReservationRules() {
    }

    /** BR-05: from today (venue-local) up to the venue's booking window; never in the past. */
    public static void requireBookableDate(LocalDate date, LocalDate today, int windowDays) {
        LocalDate last = today.plusDays(windowDays);
        if (date.isBefore(today) || date.isAfter(last)) {
            throw new BusinessRuleException(ErrorCode.BR_05, "Bookings are open from " + today + " to " + last,
                    Map.of("date", "must be between " + today + " and " + last));
        }
    }

    /** BR-01: the slot must run on that date (weekday matches, not blacked out, venue open). */
    public static Slot requireSlot(Snapshot snapshot, UUID slotId) {
        if (snapshot.closed()) {
            throw new BusinessRuleException(ErrorCode.BR_01,
                    "The venue is closed on " + snapshot.date() + (snapshot.closedReason() == null ? "" : " (" + snapshot.closedReason() + ")"),
                    Map.of("date", "venue closed"));
        }
        return snapshot.slot(slotId).orElseThrow(() -> new BusinessRuleException(ErrorCode.BR_01,
                "This time slot is not offered on " + snapshot.date(), Map.of("slotId", "not available on this date")));
    }

    /** BR-01 for guests: a slot that has already started can no longer be requested online. */
    public static void requireNotStarted(Slot slot, Instant now) {
        if (!now.isBefore(slot.startsAt())) {
            throw new BusinessRuleException(ErrorCode.BR_01, "This time slot has already started",
                    Map.of("slotId", "already started"));
        }
    }

    /** BR-01 for staff bookings: allowed until the slot ends (a late phone booking for tonight is fine). */
    public static void requireNotEnded(Slot slot, Instant now) {
        if (!now.isBefore(slot.endsAt())) {
            throw new BusinessRuleException(ErrorCode.BR_01, "This time slot has already ended",
                    Map.of("slotId", "already ended"));
        }
    }

    /** Arrival time must fall inside the slot window. */
    public static void requireArrivalInSlot(Instant arrival, Slot slot) {
        if (arrival.isBefore(slot.startsAt()) || !arrival.isBefore(slot.endsAt())) {
            throw new BusinessRuleException(ErrorCode.BR_01, "Arrival time must be within " + slot.name(),
                    Map.of("arrivalTime", "outside the slot"));
        }
    }

    /** BR-04: minSeats ≤ party ≤ maxSeats. */
    public static void requireFits(Table table, int partySize) {
        if (!table.fits(partySize)) {
            throw new BusinessRuleException(ErrorCode.BR_04,
                    "Table " + table.label() + " seats " + table.minSeats() + "–" + table.maxSeats() + ", party is " + partySize,
                    Map.of("tableId", "seats " + table.minSeats() + "–" + table.maxSeats()));
        }
    }

    public static Table requireTable(Snapshot snapshot, UUID tableId) {
        return snapshot.table(tableId).orElseThrow(() -> new ApiException(ErrorCode.VALIDATION_FAILED,
                "Unknown or archived table", Map.of("tableId", "not a bookable table of this venue")));
    }

    /** Upper sanity limit for one party's attendance (typing errors, not policy). */
    public static final int MAX_ATTENDANCE = 200;

    /**
     * BR-10: attended = male + female and at least one person arrived. The host may admit more
     * people than were booked (an exception they decide at the door); it is recorded, not refused.
     */
    public static int requireAttendance(int male, int female) {
        if (male < 0 || female < 0) {
            throw new BusinessRuleException(ErrorCode.BR_10, "Attendance cannot be negative",
                    Map.of("attendedMale", "must be ≥ 0", "attendedFemale", "must be ≥ 0"));
        }
        int attended = male + female;
        if (attended < 1) {
            throw new BusinessRuleException(ErrorCode.BR_10, "Count at least one arriving guest",
                    Map.of("attended", "must be at least 1"));
        }
        if (attended > MAX_ATTENDANCE) {
            throw new BusinessRuleException(ErrorCode.BR_10, "Attendance looks wrong: " + attended + " people",
                    Map.of("attended", "must be at most " + MAX_ATTENDANCE));
        }
        return attended;
    }

    /** "arrived 6, booked for 4 (+2)": how check-in differs from the booking, for the audit trail. */
    public static String arrivalNote(int attended, int partySize) {
        if (attended == partySize) {
            return "arrived";
        }
        int diff = attended - partySize;
        return "arrived " + attended + ", booked for " + partySize + " (" + (diff > 0 ? "+" : "") + diff + ")";
    }

    /** BR-08 (timing): a no-show only once the grace period after the arrival time has passed. */
    public static void requireNoShowDue(Instant arrival, int graceMinutes, Instant now) {
        Instant due = arrival.plus(Duration.ofMinutes(graceMinutes));
        if (now.isBefore(due)) {
            throw new BusinessRuleException(ErrorCode.BR_08,
                    "Too early for a no-show: wait until " + graceMinutes + " minutes after the arrival time",
                    Map.of("noShowAllowedFrom", due.toString()));
        }
    }

    /** Guests and agents cancel only before the slot starts; admins may cancel at any time. */
    public static void requireCancellableBeforeStart(Instant slotStart, Instant now, boolean isAdmin) {
        if (!isAdmin && !now.isBefore(slotStart)) {
            throw new ApiException(ErrorCode.CONFLICT, "This reservation can no longer be cancelled: its time has started",
                    Map.of("slotStartsAt", slotStart.toString()));
        }
    }
}
