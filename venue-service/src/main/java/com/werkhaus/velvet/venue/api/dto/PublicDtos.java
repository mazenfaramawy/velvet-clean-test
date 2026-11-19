package com.werkhaus.velvet.venue.api.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.werkhaus.velvet.venue.service.PublicVenueService;
import com.werkhaus.velvet.venue.service.ScheduleService;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/** Guest-facing shapes: no capacities, no internal IDs beyond what booking needs. */
public final class PublicDtos {

    private PublicDtos() {
    }

    public record PublicVenueResponse(UUID id, UUID organizationId, String organizationName, String name, String slug, String description,
                                      String address, String phone, String timezone, LocalDate today,
                                      LocalDate lastBookableDate) {

        public static PublicVenueResponse of(PublicVenueService.Resolved r, LocalDate today) {
            var v = r.venue();
            return new PublicVenueResponse(v.getId(), r.organization().id(), r.organization().name(), v.getName(), v.getSlug(),
                    v.getDescription(), v.getAddress(), v.getPhone(), v.getTimezone(), today,
                    today.plusDays(v.getBookingWindowDays()));
        }
    }

    public record PublicSlot(UUID id, String name,
                             @JsonFormat(pattern = "HH:mm") LocalTime startTime,
                             @JsonFormat(pattern = "HH:mm") LocalTime endTime,
                             Instant startsAt, Instant endsAt) {
    }

    public record PublicDayResponse(LocalDate date, boolean closed, String closedReason, List<PublicSlot> slots) {

        public static PublicDayResponse of(ScheduleService.DaySchedule d) {
            return new PublicDayResponse(d.date(), d.closed(), d.closedReason(), d.slots().stream()
                    .map(s -> new PublicSlot(s.slot().getId(), s.slot().getName(), s.slot().getStartTime(),
                            s.slot().getEndTime(), s.window().start().toInstant(), s.window().end().toInstant()))
                    .toList());
        }
    }
}
