package com.werkhaus.velvet.venue.api;

import com.werkhaus.velvet.venue.api.dto.VenueDtos.CreateVenueRequest;
import com.werkhaus.velvet.venue.api.dto.VenueDtos.PolicyRequest;
import com.werkhaus.velvet.venue.api.dto.VenueDtos.PolicyResponse;
import com.werkhaus.velvet.venue.api.dto.VenueDtos.UpdateVenueRequest;
import com.werkhaus.velvet.venue.api.dto.VenueDtos.VenueResponse;
import com.werkhaus.velvet.venue.service.VenueService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Venues. Reading: ADMIN (all) and AGENT (assigned). Changing: ADMIN only. */
@RestController
@RequestMapping("/api/venues")
@Tag(name = "Venues")
public class VenueController {

    static final String ADMIN = "hasAnyRole('ADMIN','SUPER_ADMIN')";
    static final String CAN_SEE_VENUE = "@venueAccess.canAccess(#venueId)";

    private final VenueService venues;

    public VenueController(VenueService venues) {
        this.venues = venues;
    }

    @GetMapping
    @Operation(summary = "Venues I can work at (agents: assigned venues only)")
    public List<VenueResponse> list() {
        return venues.list().stream().map(VenueResponse::of).toList();
    }

    @PostMapping
    @PreAuthorize(ADMIN)
    @ResponseStatus(HttpStatus.CREATED)
    public VenueResponse create(@Valid @RequestBody CreateVenueRequest b) {
        return VenueResponse.of(venues.create(new VenueService.NewVenue(b.name(), b.slug(), b.timezone(), b.capacity(),
                b.description(), b.address(), b.phone(), b.bookingWindowDays(), b.noShowGraceMinutes(),
                b.autoConfirmHighCaliber())));
    }

    @GetMapping("/{venueId}")
    @PreAuthorize(CAN_SEE_VENUE)
    public VenueResponse get(@PathVariable UUID venueId) {
        return VenueResponse.of(venues.get(venueId));
    }

    @PatchMapping("/{venueId}")
    @PreAuthorize(ADMIN)
    public VenueResponse update(@PathVariable UUID venueId, @Valid @RequestBody UpdateVenueRequest b) {
        return VenueResponse.of(venues.update(venueId, b.name(), b.slug(), b.description(), b.address(), b.phone()));
    }

    @DeleteMapping("/{venueId}")
    @PreAuthorize(ADMIN)
    @Operation(summary = "Archive a venue (stops new bookings; history is kept)")
    public ResponseEntity<Void> archive(@PathVariable UUID venueId) {
        venues.archive(venueId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{venueId}/restore")
    @PreAuthorize(ADMIN)
    public VenueResponse restore(@PathVariable UUID venueId) {
        return VenueResponse.of(venues.restore(venueId));
    }

    @GetMapping("/{venueId}/policy")
    @PreAuthorize(CAN_SEE_VENUE)
    public PolicyResponse policy(@PathVariable UUID venueId) {
        return PolicyResponse.of(venues.get(venueId));
    }

    @PutMapping("/{venueId}/policy")
    @PreAuthorize(ADMIN)
    @Operation(summary = "Capacity, booking window (BR-05), no-show grace (BR-08), VIP auto-confirm, time zone")
    public PolicyResponse updatePolicy(@PathVariable UUID venueId, @Valid @RequestBody PolicyRequest b) {
        return PolicyResponse.of(venues.updatePolicy(venueId, new VenueService.Policy(b.timezone(), b.capacity(),
                b.bookingWindowDays(), b.noShowGraceMinutes(), b.autoConfirmHighCaliber())));
    }
}
