package com.werkhaus.velvet.venue.domain;

import com.werkhaus.velvet.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Set;
import java.util.UUID;

/**
 * A bookable service window, e.g. "Slot 2, 22:00 → 00:00, every day".
 * <p>
 * <b>Service date</b>: a slot belongs to the venue-local date on which it <i>starts</i>.
 * A 22:00 → 02:00 slot on Friday runs until 02:00 Saturday but is Friday's slot.
 * When {@code end <= start} the slot ends on the following day.
 */
@Entity
@Table(name = "time_slot")
public class TimeSlot extends BaseEntity {

    private static final int MINUTES_PER_DAY = 24 * 60;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "venue_id", nullable = false, updatable = false)
    private UUID venueId;

    @Column(nullable = false, length = 60)
    private String name;

    @Column(name = "weekday_mask", nullable = false)
    private int weekdayMask;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    /** Covers allowed in this slot; null = the venue's capacity. */
    @Column(name = "capacity_override")
    private Integer capacityOverride;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(nullable = false)
    private boolean active = true;

    protected TimeSlot() {
    }

    public TimeSlot(Venue venue, String name, Set<DayOfWeek> weekdays, LocalTime start, LocalTime end,
                    Integer capacityOverride, int sortOrder) {
        this.organizationId = venue.getOrganizationId();
        this.venueId = venue.getId();
        this.name = name;
        this.sortOrder = sortOrder;
        reschedule(weekdays, start, end, capacityOverride);
    }

    public TimeSlot withFixedId(UUID id) {
        assignId(id);
        return this;
    }

    public void rename(String name, Integer sortOrder) {
        if (name != null) {
            this.name = name;
        }
        if (sortOrder != null) {
            this.sortOrder = sortOrder;
        }
    }

    public void reschedule(Set<DayOfWeek> weekdays, LocalTime start, LocalTime end, Integer capacityOverride) {
        if (start.equals(end)) {
            throw new IllegalArgumentException("A slot cannot start and end at the same time");
        }
        this.weekdayMask = Weekdays.toMask(weekdays);
        this.startTime = start;
        this.endTime = end;
        this.capacityOverride = capacityOverride;
    }

    public void archive() {
        active = false;
    }

    public void restore() {
        active = true;
    }

    // --- time logic -------------------------------------------------------------------------

    public boolean crossesMidnight() {
        return !endTime.isAfter(startTime);
    }

    public Duration length() {
        int start = startTime.toSecondOfDay() / 60;
        int end = endTime.toSecondOfDay() / 60;
        return Duration.ofMinutes(crossesMidnight() ? MINUTES_PER_DAY - start + end : end - start);
    }

    /** Runs on this service date (weekday matches and the slot is active). Blackouts are checked by the caller. */
    public boolean runsOn(LocalDate serviceDate) {
        return active && Weekdays.contains(weekdayMask, serviceDate.getDayOfWeek());
    }

    /**
     * The real start and end instants of this slot on a service date, computed in the venue's zone
     * (so daylight-saving changes are respected), crossing into the next day when needed.
     */
    public Window windowOn(LocalDate serviceDate, ZoneId zone) {
        ZonedDateTime start = serviceDate.atTime(startTime).atZone(zone);
        LocalDate endDate = crossesMidnight() ? serviceDate.plusDays(1) : serviceDate;
        ZonedDateTime end = endDate.atTime(endTime).atZone(zone);
        return new Window(start, end);
    }

    /** The minute ranges of the week [from, to) this slot occupies; used to detect overlaps. */
    public int[][] weeklyMinuteRanges() {
        int week = 7 * MINUTES_PER_DAY;
        int start = startTime.toSecondOfDay() / 60;
        int len = (int) length().toMinutes();
        return Weekdays.fromMask(weekdayMask).stream()
                .map(d -> {
                    int from = (d.getValue() - 1) * MINUTES_PER_DAY + start;
                    return new int[] {from, from + len};
                })
                .flatMap(r -> r[1] <= week
                        ? java.util.stream.Stream.of(r)
                        : java.util.stream.Stream.of(new int[] {r[0], week}, new int[] {0, r[1] - week}))
                .toArray(int[][]::new);
    }

    public boolean overlaps(TimeSlot other) {
        for (int[] a : weeklyMinuteRanges()) {
            for (int[] b : other.weeklyMinuteRanges()) {
                if (a[0] < b[1] && b[0] < a[1]) {
                    return true;
                }
            }
        }
        return false;
    }

    public record Window(ZonedDateTime start, ZonedDateTime end) {
    }

    // --- read ---------------------------------------------------------------------------------

    public UUID getOrganizationId() {
        return organizationId;
    }

    public UUID getVenueId() {
        return venueId;
    }

    public String getName() {
        return name;
    }

    public Set<DayOfWeek> getWeekdays() {
        return Weekdays.fromMask(weekdayMask);
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public LocalTime getEndTime() {
        return endTime;
    }

    public Integer getCapacityOverride() {
        return capacityOverride;
    }

    public int effectiveCapacity(Venue venue) {
        return capacityOverride != null ? capacityOverride : venue.getCapacity();
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public boolean isActive() {
        return active;
    }
}
