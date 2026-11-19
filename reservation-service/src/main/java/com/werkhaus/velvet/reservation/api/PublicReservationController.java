package com.werkhaus.velvet.reservation.api;

import com.werkhaus.velvet.reservation.api.dto.AvailabilityDtos.PublicAvailabilityResponse;
import com.werkhaus.velvet.reservation.api.dto.ReservationDtos.PublicCancelBody;
import com.werkhaus.velvet.reservation.api.dto.ReservationDtos.PublicRequestBody;
import com.werkhaus.velvet.reservation.api.dto.ReservationDtos.PublicReservationResponse;
import com.werkhaus.velvet.reservation.service.AvailabilityService;
import com.werkhaus.velvet.reservation.service.BookingService;
import com.werkhaus.velvet.reservation.service.LifecycleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.Clock;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** No login. Rate-limited at the gateway per IP and per phone. */
@RestController
@Tag(name = "Public booking")
public class PublicReservationController {

    private final AvailabilityService availability;
    private final BookingService booking;
    private final LifecycleService lifecycle;
    private final Clock clock;

    public PublicReservationController(AvailabilityService availability, BookingService booking, LifecycleService lifecycle,
                                       Clock clock) {
        this.availability = availability;
        this.booking = booking;
        this.lifecycle = lifecycle;
        this.clock = clock;
    }

    @GetMapping("/api/public/venues/{orgSlug}/{venueSlug}/availability")
    @Operation(summary = "Which slots can take a party of this size on a date (400 BR-05 outside the window)")
    public PublicAvailabilityResponse availability(@PathVariable String orgSlug, @PathVariable String venueSlug,
                                                   @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                                   @RequestParam(defaultValue = "2") @Min(1) @Max(50) int partySize) {
        return PublicAvailabilityResponse.of(availability.publicDay(orgSlug, venueSlug, date, partySize));
    }

    @PostMapping("/api/public/venues/{orgSlug}/{venueSlug}/reservation-requests")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Request a table (PENDING; VIP guests may be CONFIRMED at once)",
            description = "400 BR-01/BR-04/BR-05/BR-12 · 403 BR-06 · 409 BR-02/BR-13")
    public PublicReservationResponse request(@PathVariable String orgSlug, @PathVariable String venueSlug,
                                             @Valid @RequestBody PublicRequestBody b) {
        var r = booking.publicRequest(orgSlug, venueSlug, b.date(), b.slotId(), b.partySize(),
                new BookingService.GuestDetails(b.fullName(), b.phone(), b.email()), b.note());
        return PublicReservationResponse.of(r, clock.instant());
    }

    @GetMapping("/api/public/reservations/{bookingCode}")
    @Operation(summary = "Look up a booking with its code and the phone it was made with")
    public PublicReservationResponse lookup(@PathVariable String bookingCode, @RequestParam String phone) {
        return PublicReservationResponse.of(lifecycle.findByCodeAndPhone(bookingCode, phone), clock.instant());
    }

    @PostMapping("/api/public/reservations/{bookingCode}/cancel")
    @Operation(summary = "Cancel with booking code + phone, before the slot starts")
    public PublicReservationResponse cancel(@PathVariable String bookingCode, @Valid @RequestBody PublicCancelBody b) {
        return PublicReservationResponse.of(lifecycle.cancelByGuest(bookingCode, b.phone()), clock.instant());
    }
}
