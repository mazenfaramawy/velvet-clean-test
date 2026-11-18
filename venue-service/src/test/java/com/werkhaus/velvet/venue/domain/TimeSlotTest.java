package com.werkhaus.velvet.venue.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.DayOfWeek;
import java.time.Duration;
import java.util.EnumSet;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TimeSlotTest {

    static final ZoneId CAIRO = ZoneId.of("Africa/Cairo");
    final Venue venue = new Venue(UUID.randomUUID(), "Lune", "lune", "Africa/Cairo", 80);

    TimeSlot slot(String start, String end, Set<DayOfWeek> days) {
        return new TimeSlot(venue, "s", days, LocalTime.parse(start), LocalTime.parse(end), null, 0);
    }

    TimeSlot everyDay(String start, String end) {
        return slot(start, end, EnumSet.allOf(DayOfWeek.class));
    }

    @Test
    void normalSlotStaysOnItsDay() {
        TimeSlot brunch = everyDay("16:00", "19:00");
        assertThat(brunch.crossesMidnight()).isFalse();
        assertThat(brunch.length()).isEqualTo(Duration.ofHours(3));
        // Wednesday 18 Nov 2026, Cairo is UTC+2 in winter
        TimeSlot.Window w = brunch.windowOn(LocalDate.of(2026, 11, 18), CAIRO);
        assertThat(w.start().toInstant()).isEqualTo(Instant.parse("2026-11-18T14:00:00Z"));
        assertThat(w.end().toInstant()).isEqualTo(Instant.parse("2026-11-18T17:00:00Z"));
    }

    @Test
    void slotEndingAtMidnightEndsOnTheNextDay() {
        TimeSlot late = everyDay("22:00", "00:00");
        assertThat(late.crossesMidnight()).isTrue();
        assertThat(late.length()).isEqualTo(Duration.ofHours(2));
        TimeSlot.Window w = late.windowOn(LocalDate.of(2026, 11, 18), CAIRO);
        assertThat(w.end().toLocalDate()).isEqualTo(LocalDate.of(2026, 11, 19));
        assertThat(w.end().toInstant()).isEqualTo(Instant.parse("2026-11-18T22:00:00Z"));
    }

    @Test
    void slotCrossingMidnightBelongsToTheDayItStarts() {
        TimeSlot club = slot("22:00", "02:00", EnumSet.of(DayOfWeek.FRIDAY));
        assertThat(club.length()).isEqualTo(Duration.ofHours(4));
        LocalDate friday = LocalDate.of(2026, 11, 20);
        assertThat(club.runsOn(friday)).isTrue();
        assertThat(club.runsOn(friday.plusDays(1))).as("Saturday 00:00-02:00 is still Friday's slot").isFalse();
        TimeSlot.Window w = club.windowOn(friday, CAIRO);
        assertThat(w.start().toInstant()).isEqualTo(Instant.parse("2026-11-20T20:00:00Z"));
        assertThat(w.end().toInstant()).isEqualTo(Instant.parse("2026-11-21T00:00:00Z"));
    }

    @Test
    void windowsFollowDaylightSavingTime() {
        // Egypt observes DST again since 2023 (UTC+3 in summer).
        TimeSlot dinner = everyDay("19:00", "22:00");
        TimeSlot.Window summer = dinner.windowOn(LocalDate.of(2026, 7, 15), CAIRO);
        assertThat(summer.start().toInstant()).isEqualTo(Instant.parse("2026-07-15T16:00:00Z"));
        TimeSlot.Window winter = dinner.windowOn(LocalDate.of(2026, 12, 15), CAIRO);
        assertThat(winter.start().toInstant()).isEqualTo(Instant.parse("2026-12-15T17:00:00Z"));
    }

    @Test
    void onlyRunsOnItsWeekdays() {
        TimeSlot weekend = slot("12:00", "15:00", EnumSet.of(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY));
        assertThat(weekend.runsOn(LocalDate.of(2026, 11, 20))).isTrue();  // Friday
        assertThat(weekend.runsOn(LocalDate.of(2026, 11, 22))).isFalse(); // Sunday
        weekend.archive();
        assertThat(weekend.runsOn(LocalDate.of(2026, 11, 20))).as("archived slots never run").isFalse();
    }

    @Test
    void backToBackSlotsDoNotOverlap() {
        assertThat(everyDay("16:00", "19:00").overlaps(everyDay("19:00", "22:00"))).isFalse();
        assertThat(everyDay("19:00", "22:00").overlaps(everyDay("22:00", "00:00"))).isFalse();
    }

    @Test
    void overlappingSlotsAreDetected() {
        assertThat(everyDay("18:00", "21:00").overlaps(everyDay("20:00", "23:00"))).isTrue();
    }

    @Test
    void slotsOnDifferentDaysDoNotOverlap() {
        assertThat(slot("19:00", "22:00", EnumSet.of(DayOfWeek.MONDAY))
                .overlaps(slot("19:00", "22:00", EnumSet.of(DayOfWeek.TUESDAY)))).isFalse();
    }

    @Test
    void lateSlotSpillingIntoTheNextMorningIsDetected() {
        TimeSlot club = slot("23:00", "03:00", EnumSet.of(DayOfWeek.MONDAY));
        assertThat(club.overlaps(slot("01:00", "04:00", EnumSet.of(DayOfWeek.TUESDAY)))).isTrue();
        assertThat(club.overlaps(slot("03:00", "05:00", EnumSet.of(DayOfWeek.TUESDAY)))).isFalse();
    }

    @Test
    void sundayNightSpillsIntoMondayMorningAcrossTheWeekBoundary() {
        TimeSlot sunday = slot("23:00", "02:00", EnumSet.of(DayOfWeek.SUNDAY));
        assertThat(sunday.overlaps(slot("01:00", "03:00", EnumSet.of(DayOfWeek.MONDAY)))).isTrue();
    }

    @Test
    void zeroLengthSlotIsRejected() {
        assertThatThrownBy(() -> everyDay("19:00", "19:00")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void weekdayMaskRoundTrips() {
        Set<DayOfWeek> days = EnumSet.of(DayOfWeek.MONDAY, DayOfWeek.THURSDAY, DayOfWeek.SUNDAY);
        assertThat(Weekdays.fromMask(Weekdays.toMask(days))).isEqualTo(days);
        assertThat(Weekdays.toMask(EnumSet.allOf(DayOfWeek.class))).isEqualTo(Weekdays.ALL);
    }
}
