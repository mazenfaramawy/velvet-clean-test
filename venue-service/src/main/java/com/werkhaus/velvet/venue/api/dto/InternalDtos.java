package com.werkhaus.velvet.venue.api.dto;

import com.werkhaus.velvet.venue.domain.DiningTable;
import com.werkhaus.velvet.venue.domain.Venue;
import com.werkhaus.velvet.venue.service.ScheduleService;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Service-to-service shapes (never routed by the gateway). */
public final class InternalDtos {

    private InternalDtos() {
    }

    public record Ownership(@NotNull @Size(max = 200) Set<@NotNull UUID> venueIds) {
    }

    public record SnapshotTable(UUID id, UUID areaId, String areaName, String label, int minSeats, int maxSeats) {
    }

    /**
     * Everything reservation-service needs to validate a booking on one date, in one call:
     * policy (BR-02/04/05/08), the slots that run (BR-01) and the bookable tables.
     */
    public record VenueSnapshot(UUID venueId, UUID organizationId, String name, String timezone, int capacity,
                                int bookingWindowDays, int noShowGraceMinutes, boolean autoConfirmHighCaliber,
                                LocalDate date, LocalDate today, boolean closed, String closedReason,
                                List<ScheduleDtos.SlotOnDateResponse> slots, List<SnapshotTable> tables) {

        public static VenueSnapshot of(ScheduleService.DaySchedule day, LocalDate today, List<DiningTable> tables,
                                       Map<UUID, String> areaNames) {
            Venue v = day.venue();
            return new VenueSnapshot(v.getId(), v.getOrganizationId(), v.getName(), v.getTimezone(), v.getCapacity(),
                    v.getBookingWindowDays(), v.getNoShowGraceMinutes(), v.isAutoConfirmHighCaliber(),
                    day.date(), today, day.closed(), day.closedReason(),
                    day.slots().stream().map(ScheduleDtos.SlotOnDateResponse::of).toList(),
                    tables.stream().map(t -> new SnapshotTable(t.getId(), t.getAreaId(), areaNames.get(t.getAreaId()),
                            t.getLabel(), t.getMinSeats(), t.getMaxSeats())).toList());
        }
    }
}
