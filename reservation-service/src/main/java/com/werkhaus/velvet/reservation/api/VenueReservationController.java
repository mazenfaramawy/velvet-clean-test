package com.werkhaus.velvet.reservation.api;

import com.werkhaus.velvet.reservation.api.dto.AvailabilityDtos.BoardResponse;
import com.werkhaus.velvet.reservation.api.dto.AvailabilityDtos.DashboardResponse;
import com.werkhaus.velvet.reservation.api.dto.ReservationDtos.DirectBookingBody;
import com.werkhaus.velvet.reservation.api.dto.ReservationDtos.ReservationResponse;
import com.werkhaus.velvet.reservation.api.dto.ReservationDtos.WalkInBody;
import com.werkhaus.velvet.reservation.domain.ReservationStatus;
import com.werkhaus.velvet.reservation.service.AvailabilityService;
import com.werkhaus.velvet.reservation.service.BookingService;
import com.werkhaus.velvet.reservation.service.ReservationQueries;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Per-venue staff screens. ADMIN: every venue; AGENT: assigned venues only. */
@RestController
@RequestMapping("/api/venues/{venueId}")
@PreAuthorize("@venueAccess.canAccess(#venueId)")
@Tag(name = "Reservations by venue")
public class VenueReservationController {

    private final ReservationQueries queries;
    private final BookingService booking;
    private final AvailabilityService availability;

    public VenueReservationController(ReservationQueries queries, BookingService booking, AvailabilityService availability) {
        this.queries = queries;
        this.booking = booking;
        this.availability = availability;
    }

    @GetMapping("/reservations")
    @Operation(summary = "Reservations on a date (filter by slot, status; search name / phone / booking code)")
    public List<ReservationResponse> list(@PathVariable UUID venueId,
                                          @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                          @RequestParam(required = false) UUID slotId,
                                          @RequestParam(required = false) ReservationStatus status,
                                          @RequestParam(required = false) String q) {
        return queries.list(venueId, date, slotId, status, q).stream().map(ReservationResponse::of).toList();
    }

    @GetMapping("/requests")
    @Operation(summary = "Requests waiting for approval, for every upcoming date (nothing waits unseen)")
    public List<ReservationResponse> requests(@PathVariable UUID venueId) {
        return queries.pendingRequests(venueId).stream().map(ReservationResponse::of).toList();
    }

    @GetMapping("/reservations/search")
    @Operation(summary = "Find a booking on any date by name, phone or booking code (up to 50)")
    public List<ReservationResponse> search(@PathVariable UUID venueId, @RequestParam String q) {
        return queries.searchAllDates(venueId, q).stream().map(ReservationResponse::of).toList();
    }

    @PostMapping("/reservations")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Direct booking (phone / DM): CONFIRMED immediately")
    public ReservationResponse book(@PathVariable UUID venueId, @Valid @RequestBody DirectBookingBody b) {
        return ReservationResponse.of(booking.directBooking(venueId, b.date(), b.slotId(), b.partySize(),
                new BookingService.GuestDetails(b.fullName(), b.phone(), b.email()), b.tableId(), b.arrivalTime(), b.note()));
    }

    @PostMapping("/walk-ins")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Walk-in: ARRIVED immediately (slot defaults to the one running now or next)")
    public ReservationResponse walkIn(@PathVariable UUID venueId, @Valid @RequestBody WalkInBody b) {
        return ReservationResponse.of(booking.walkIn(venueId, b.slotId(), b.partySize(), b.attendedMale(), b.attendedFemale(),
                new BookingService.GuestDetails(b.fullName(), b.phone(), b.email()), b.tableId()));
    }

    @GetMapping("/availability")
    @Operation(summary = "Tables view: every table's state in a slot, plus counters")
    public BoardResponse board(@PathVariable UUID venueId,
                               @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                               @RequestParam UUID slotId) {
        return BoardResponse.of(availability.board(venueId, date, slotId));
    }

    @GetMapping("/dashboard")
    @Operation(summary = "Live counters: covers booked vs capacity, tables, arrived, walk-ins, pending")
    public DashboardResponse dashboard(@PathVariable UUID venueId,
                                       @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                       @RequestParam UUID slotId) {
        return DashboardResponse.of(availability.board(venueId, date, slotId));
    }
}
