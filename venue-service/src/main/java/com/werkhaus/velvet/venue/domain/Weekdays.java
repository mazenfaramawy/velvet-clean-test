package com.werkhaus.velvet.venue.domain;

import java.time.DayOfWeek;
import java.util.Collection;
import java.util.EnumSet;
import java.util.Set;

/** Set of weekdays stored as a 7-bit mask (bit 0 = Monday … bit 6 = Sunday). */
public final class Weekdays {

    public static final int ALL = 0b1111111;

    private Weekdays() {
    }

    public static int toMask(Collection<DayOfWeek> days) {
        int mask = 0;
        for (DayOfWeek d : days) {
            mask |= bit(d);
        }
        return mask;
    }

    public static Set<DayOfWeek> fromMask(int mask) {
        Set<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
        for (DayOfWeek d : DayOfWeek.values()) {
            if ((mask & bit(d)) != 0) {
                days.add(d);
            }
        }
        return days;
    }

    public static boolean contains(int mask, DayOfWeek day) {
        return (mask & bit(day)) != 0;
    }

    private static int bit(DayOfWeek d) {
        return 1 << (d.getValue() - 1);
    }
}
