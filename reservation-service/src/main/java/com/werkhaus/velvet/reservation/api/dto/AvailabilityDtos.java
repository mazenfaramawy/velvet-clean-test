package com.werkhaus.velvet.reservation.api.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.werkhaus.velvet.reservation.domain.ReservationStatus;
import com.werkhaus.velvet.reservation.service.AvailabilityService;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public final class AvailabilityDtos {

    private AvailabilityDtos() {
    }

    public record PublicSlotResponse(UUID id, String name,
                                     @JsonFormat(pattern = "HH:mm") LocalTime startTime,
                                     @JsonFormat(pattern = "HH:mm") LocalTime endTime,
                                     Instant startsAt, AvailabilityService.SlotState state) {
    }

    public record PublicAvailabilityResponse(LocalDate date, boolean closed, String closedReason, int maxPartySize,
                                             List<PublicSlotResponse> slots) {
        public static PublicAvailabilityResponse of(AvailabilityService.PublicDay d) {
            return new PublicAvailabilityResponse(d.date(), d.closed(), d.closedReason(), d.maxPartySize(),
                    d.slots().stream().map(s -> new PublicSlotResponse(s.slot().id(), s.slot().name(),
                            s.slot().startTime(), s.slot().endTime(), s.slot().startsAt(), s.state())).toList());
        }
    }

    public record SlotRef(UUID id, String name,
                          @JsonFormat(pattern = "HH:mm") LocalTime startTime,
                          @JsonFormat(pattern = "HH:mm") LocalTime endTime,
                          Instant startsAt, Instant endsAt) {
    }

    public record TableReservation(UUID id, String bookingCode, ReservationStatus status, String guestName,
                                   int partySize, Instant arrivalAt, boolean highCaliber) {
    }

    public record TableStateResponse(UUID id, String label, UUID areaId, String areaName, int minSeats, int maxSeats,
                                     AvailabilityService.TableState state, TableReservation reservation) {
    }

    /** Tables view: every table of the venue with its state in the chosen slot. */
    public record BoardResponse(LocalDate date, SlotRef slot, AvailabilityService.Counters counters,
                                List<TableStateResponse> tables) {
        public static BoardResponse of(AvailabilityService.SlotBoard b) {
            var s = b.slot();
            return new BoardResponse(b.snapshot().date(),
                    new SlotRef(s.id(), s.name(), s.startTime(), s.endTime(), s.startsAt(), s.endsAt()),
                    b.counters(),
                    b.tables().stream().map(t -> new TableStateResponse(t.table().id(), t.table().label(),
                            t.table().areaId(), t.table().areaName(), t.table().minSeats(), t.table().maxSeats(), t.state(),
                            t.reservation() == null ? null : new TableReservation(t.reservation().getId(),
                                    t.reservation().getBookingCode(), t.reservation().getStatus(),
                                    t.reservation().getGuestName(), t.reservation().getPartySize(),
                                    t.reservation().getArrivalAt(), t.reservation().isHighCaliber()))).toList());
        }
    }

    /** The live counters strip for one venue / date / slot. */
    public record DashboardResponse(LocalDate date, SlotRef slot, AvailabilityService.Counters counters) {
        public static DashboardResponse of(AvailabilityService.SlotBoard b) {
            var s = b.slot();
            return new DashboardResponse(b.snapshot().date(),
                    new SlotRef(s.id(), s.name(), s.startTime(), s.endTime(), s.startsAt(), s.endsAt()), b.counters());
        }
    }
}
