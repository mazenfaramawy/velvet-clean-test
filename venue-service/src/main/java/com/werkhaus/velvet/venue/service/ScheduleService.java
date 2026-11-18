package com.werkhaus.velvet.venue.service;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.BusinessRuleException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.venue.domain.BlackoutDate;
import com.werkhaus.velvet.venue.domain.TimeSlot;
import com.werkhaus.velvet.venue.domain.Venue;
import com.werkhaus.velvet.venue.repository.BlackoutDateRepository;
import com.werkhaus.velvet.venue.repository.TimeSlotRepository;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Weekly slots, blackout dates, and "what runs on date X" (BR-01 input).
 * Active slots of one venue may not overlap: every moment belongs to at most one slot, which keeps
 * capacity (BR-02) and "which slot is this walk-in in" unambiguous.
 */
@Service
public class ScheduleService {

    private final VenueService venues;
    private final TimeSlotRepository slots;
    private final BlackoutDateRepository blackouts;
    private final Clock clock;

    public ScheduleService(VenueService venues, TimeSlotRepository slots, BlackoutDateRepository blackouts, Clock clock) {
        this.venues = venues;
        this.slots = slots;
        this.blackouts = blackouts;
        this.clock = clock;
    }

    public record SlotOnDate(TimeSlot slot, TimeSlot.Window window, int capacity) {
    }

    /** What the venue offers on a service date: nothing if blacked out, else the slots that run. */
    public record DaySchedule(Venue venue, LocalDate date, boolean closed, String closedReason, List<SlotOnDate> slots) {
    }

    // --- slots ------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<TimeSlot> slots(UUID venueId) {
        return slots.findByVenueIdOrderBySortOrderAscStartTimeAsc(venues.get(venueId).getId());
    }

    @Transactional
    public TimeSlot createSlot(UUID venueId, String name, Set<DayOfWeek> weekdays, LocalTime start, LocalTime end,
                               Integer capacityOverride, Integer sortOrder) {
        Venue venue = venues.get(venueId);
        TimeSlot slot = newSlot(venue, name, weekdays, start, end, capacityOverride, sortOrder);
        requireNoOverlap(slot);
        return slots.save(slot);
    }

    @Transactional
    public TimeSlot updateSlot(UUID venueId, UUID slotId, String name, Set<DayOfWeek> weekdays, LocalTime start,
                               LocalTime end, Integer capacityOverride, Integer sortOrder) {
        TimeSlot slot = slot(venueId, slotId);
        slot.rename(name == null ? null : name.trim(), sortOrder);
        try {
            slot.reschedule(weekdays == null ? slot.getWeekdays() : weekdays,
                    start == null ? slot.getStartTime() : start,
                    end == null ? slot.getEndTime() : end,
                    capacityOverride);
        } catch (IllegalArgumentException e) {
            throw invalidTimes();
        }
        if (slot.isActive()) {
            requireNoOverlap(slot);
        }
        return slot;
    }

    /**
     * Slots are archived, never deleted, so past and future reservations keep pointing at them.
     * An archived slot stops accepting new bookings immediately.
     */
    @Transactional
    public void archiveSlot(UUID venueId, UUID slotId) {
        slot(venueId, slotId).archive();
    }

    @Transactional
    public TimeSlot restoreSlot(UUID venueId, UUID slotId) {
        TimeSlot slot = slot(venueId, slotId);
        slot.restore();
        requireNoOverlap(slot);
        return slot;
    }

    // --- blackout dates ---------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<BlackoutDate> upcomingBlackouts(UUID venueId) {
        Venue venue = venues.get(venueId);
        return blackouts.findByVenueIdAndDateGreaterThanEqualOrderByDate(venue.getId(), today(venue).minusDays(1));
    }

    @Transactional
    public BlackoutDate addBlackout(UUID venueId, LocalDate date, String reason) {
        Venue venue = venues.get(venueId);
        if (blackouts.existsByVenueIdAndDate(venue.getId(), date)) {
            throw new ApiException(ErrorCode.CONFLICT, "This date is already blacked out", Map.of("date", "already blacked out"));
        }
        return blackouts.save(new BlackoutDate(venue, date, reason));
    }

    @Transactional
    public void removeBlackout(UUID venueId, UUID blackoutId) {
        Venue venue = venues.get(venueId);
        blackouts.delete(blackouts.findByIdAndVenueId(blackoutId, venue.getId())
                .orElseThrow(() -> ApiException.notFound("Blackout date", blackoutId)));
    }

    // --- day schedule -----------------------------------------------------------------------

    @Transactional(readOnly = true)
    public DaySchedule dayFor(UUID venueId, LocalDate date) {
        return dayFor(venues.get(venueId), date);
    }

    /** Works for any venue entity (also the public / internal paths that resolved it themselves). */
    @Transactional(readOnly = true)
    public DaySchedule dayFor(Venue venue, LocalDate date) {
        Optional<BlackoutDate> blackout = blackouts.findByVenueIdAndDate(venue.getId(), date);
        if (blackout.isPresent() || !venue.isActive()) {
            return new DaySchedule(venue, date, true, blackout.map(BlackoutDate::getReason).orElse("Venue unavailable"), List.of());
        }
        List<SlotOnDate> running = slots.findByVenueIdAndActiveTrueOrderByStartTimeAsc(venue.getId()).stream()
                .filter(s -> s.runsOn(date))
                .map(s -> new SlotOnDate(s, s.windowOn(date, venue.zone()), s.effectiveCapacity(venue)))
                .toList();
        return new DaySchedule(venue, date, false, null, running);
    }

    /** BR-05: today (venue-local) up to the venue's booking window, never in the past. */
    public void requireBookable(Venue venue, LocalDate date) {
        LocalDate today = today(venue);
        LocalDate last = today.plusDays(venue.getBookingWindowDays());
        if (date.isBefore(today) || date.isAfter(last)) {
            throw new BusinessRuleException(ErrorCode.BR_05,
                    "Bookings are open from " + today + " to " + last,
                    Map.of("date", "must be between " + today + " and " + last));
        }
    }

    public LocalDate today(Venue venue) {
        return LocalDate.now(clock.withZone(venue.zone()));
    }

    // --- helpers ----------------------------------------------------------------------------

    private TimeSlot slot(UUID venueId, UUID slotId) {
        UUID venue = venues.get(venueId).getId();
        return slots.findById(slotId).filter(s -> s.getVenueId().equals(venue))
                .orElseThrow(() -> ApiException.notFound("Slot", slotId));
    }

    private static TimeSlot newSlot(Venue venue, String name, Set<DayOfWeek> weekdays, LocalTime start, LocalTime end,
                                    Integer capacityOverride, Integer sortOrder) {
        try {
            return new TimeSlot(venue, name.trim(), weekdays, start, end, capacityOverride, sortOrder == null ? 0 : sortOrder);
        } catch (IllegalArgumentException e) {
            throw invalidTimes();
        }
    }

    private void requireNoOverlap(TimeSlot candidate) {
        List<String> clashes = slots.findByVenueIdAndActiveTrueOrderByStartTimeAsc(candidate.getVenueId()).stream()
                .filter(s -> !s.getId().equals(candidate.getId()))
                .filter(candidate::overlaps)
                .map(TimeSlot::getName)
                .toList();
        if (!clashes.isEmpty()) {
            throw new ApiException(ErrorCode.CONFLICT, "Slot overlaps " + String.join(", ", clashes),
                    Map.of("startTime", "overlaps " + String.join(", ", clashes)));
        }
    }

    private static ApiException invalidTimes() {
        return new ApiException(ErrorCode.VALIDATION_FAILED, null, Map.of("endTime", "must differ from startTime"));
    }
}
