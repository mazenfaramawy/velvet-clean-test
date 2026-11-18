package com.werkhaus.velvet.venue.api.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.werkhaus.velvet.venue.domain.BlackoutDate;
import com.werkhaus.velvet.venue.domain.TimeSlot;
import com.werkhaus.velvet.venue.service.ScheduleService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class ScheduleDtos {

    private ScheduleDtos() {
    }

    /** Times are venue-local "HH:mm". endTime ≤ startTime means the slot ends the next day. */
    public record SlotRequest(
            @NotBlank @Size(max = 60) String name,
            @NotEmpty Set<@NotNull DayOfWeek> weekdays,
            @NotNull @JsonFormat(pattern = "HH:mm") LocalTime startTime,
            @NotNull @JsonFormat(pattern = "HH:mm") LocalTime endTime,
            @Min(1) @Max(5000) Integer capacityOverride,
            @Min(0) Integer sortOrder) {
    }

    public record SlotUpdateRequest(
            @Size(min = 1, max = 60) String name,
            @Size(min = 1) Set<@NotNull DayOfWeek> weekdays,
            @JsonFormat(pattern = "HH:mm") LocalTime startTime,
            @JsonFormat(pattern = "HH:mm") LocalTime endTime,
            @Min(1) @Max(5000) Integer capacityOverride,
            @Min(0) Integer sortOrder) {
    }

    public record SlotResponse(UUID id, String name, Set<DayOfWeek> weekdays,
                               @JsonFormat(pattern = "HH:mm") LocalTime startTime,
                               @JsonFormat(pattern = "HH:mm") LocalTime endTime,
                               boolean crossesMidnight, Integer capacityOverride, int sortOrder, boolean active) {

        public static SlotResponse of(TimeSlot s) {
            return new SlotResponse(s.getId(), s.getName(), s.getWeekdays(), s.getStartTime(), s.getEndTime(),
                    s.crossesMidnight(), s.getCapacityOverride(), s.getSortOrder(), s.isActive());
        }
    }

    public record BlackoutRequest(@NotNull LocalDate date, @Size(max = 200) String reason) {
    }

    public record BlackoutResponse(UUID id, LocalDate date, String reason) {

        public static BlackoutResponse of(BlackoutDate b) {
            return new BlackoutResponse(b.getId(), b.getDate(), b.getReason());
        }
    }

    /** One slot as it actually runs on a date: real start/end instants (UTC) and covers allowed. */
    public record SlotOnDateResponse(UUID id, String name,
                                     @JsonFormat(pattern = "HH:mm") LocalTime startTime,
                                     @JsonFormat(pattern = "HH:mm") LocalTime endTime,
                                     Instant startsAt, Instant endsAt, int capacity) {

        public static SlotOnDateResponse of(ScheduleService.SlotOnDate s) {
            return new SlotOnDateResponse(s.slot().getId(), s.slot().getName(), s.slot().getStartTime(),
                    s.slot().getEndTime(), s.window().start().toInstant(), s.window().end().toInstant(), s.capacity());
        }
    }

    public record DayScheduleResponse(LocalDate date, String timezone, boolean closed, String closedReason,
                                      List<SlotOnDateResponse> slots) {

        public static DayScheduleResponse of(ScheduleService.DaySchedule d) {
            return new DayScheduleResponse(d.date(), d.venue().getTimezone(), d.closed(), d.closedReason(),
                    d.slots().stream().map(SlotOnDateResponse::of).toList());
        }
    }
}
