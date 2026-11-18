package com.werkhaus.velvet.venue.api;

import com.werkhaus.velvet.venue.api.dto.PublicDtos.PublicDayResponse;
import com.werkhaus.velvet.venue.api.dto.PublicDtos.PublicVenueResponse;
import com.werkhaus.velvet.venue.service.PublicVenueService;
import com.werkhaus.velvet.venue.service.ScheduleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** No login. Used by the guest booking page /book/{orgSlug}/{venueSlug}. */
@RestController
@RequestMapping("/api/public/venues/{orgSlug}/{venueSlug}")
@Tag(name = "Public booking")
public class PublicVenueController {

    private final PublicVenueService publicVenues;
    private final ScheduleService schedule;

    public PublicVenueController(PublicVenueService publicVenues, ScheduleService schedule) {
        this.publicVenues = publicVenues;
        this.schedule = schedule;
    }

    @GetMapping
    @Operation(summary = "Venue details and the bookable date range")
    public PublicVenueResponse venue(@PathVariable String orgSlug, @PathVariable String venueSlug) {
        var resolved = publicVenues.resolve(orgSlug, venueSlug);
        return PublicVenueResponse.of(resolved, schedule.today(resolved.venue()));
    }

    @GetMapping("/slots")
    @Operation(summary = "Slots offered on a date (400 BR-05 outside the booking window)")
    public PublicDayResponse slots(@PathVariable String orgSlug, @PathVariable String venueSlug,
                                   @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return PublicDayResponse.of(publicVenues.day(orgSlug, venueSlug, date));
    }
}
