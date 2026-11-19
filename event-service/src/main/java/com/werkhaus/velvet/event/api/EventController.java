package com.werkhaus.velvet.event.api;

import com.werkhaus.velvet.event.api.dto.EventDtos.CheckInBody;
import com.werkhaus.velvet.event.api.dto.EventDtos.CheckInResponse;
import com.werkhaus.velvet.event.api.dto.EventDtos.CreateEventBody;
import com.werkhaus.velvet.event.api.dto.EventDtos.EventResponse;
import com.werkhaus.velvet.event.api.dto.EventDtos.IssuePassBody;
import com.werkhaus.velvet.event.api.dto.EventDtos.PassResponse;
import com.werkhaus.velvet.event.api.dto.EventDtos.UpdateEventBody;
import com.werkhaus.velvet.event.service.EventService;
import com.werkhaus.velvet.event.service.PassService;
import com.werkhaus.velvet.event.service.QrCodes;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Events and passes. ADMIN creates and cancels events; ADMIN and AGENT (assigned venues) issue,
 * revoke and scan passes.
 */
@RestController
@PreAuthorize("hasAnyRole('ADMIN','AGENT','SUPER_ADMIN')")
@Tag(name = "Events & passes")
public class EventController {

    private static final String ADMIN = "hasAnyRole('ADMIN','SUPER_ADMIN')";

    private final EventService events;
    private final PassService passes;

    public EventController(EventService events, PassService passes) {
        this.events = events;
        this.passes = passes;
    }

    @GetMapping("/api/venues/{venueId}/events")
    @PreAuthorize("@venueAccess.canAccess(#venueId)")
    @Operation(summary = "Upcoming events at a venue")
    public List<EventResponse> list(@PathVariable UUID venueId) {
        return events.upcoming(venueId).stream().map(e -> EventResponse.of(e, events.admitsIssued(e.getId()))).toList();
    }

    @PostMapping("/api/venues/{venueId}/events")
    @PreAuthorize(ADMIN)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create an event (times venue-local HH:mm; an end before the start runs past midnight)")
    public EventResponse create(@PathVariable UUID venueId, @Valid @RequestBody CreateEventBody b) {
        return EventResponse.of(events.create(venueId, b.name(), b.description(), b.date(), b.startTime(), b.endTime(), b.capacity()), 0);
    }

    @GetMapping("/api/events/{id}")
    public EventResponse get(@PathVariable UUID id) {
        return EventResponse.of(events.get(id), events.admitsIssued(id));
    }

    @PatchMapping("/api/events/{id}")
    @PreAuthorize(ADMIN)
    public EventResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateEventBody b) {
        return EventResponse.of(events.update(id, b.name(), b.description(), b.capacity()), events.admitsIssued(id));
    }

    @PostMapping("/api/events/{id}/cancel")
    @PreAuthorize(ADMIN)
    @Operation(summary = "Cancel the event: its passes stop working")
    public EventResponse cancel(@PathVariable UUID id) {
        return EventResponse.of(events.cancel(id), events.admitsIssued(id));
    }

    @GetMapping("/api/events/{id}/passes")
    public List<PassResponse> passes(@PathVariable UUID id) {
        return passes.forEvent(id).stream().map(PassResponse::of).toList();
    }

    @PostMapping("/api/events/{id}/passes")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Issue a pass to a guest (one live pass per guest; 409 when the event is full)")
    public PassResponse issue(@PathVariable UUID id, @Valid @RequestBody IssuePassBody b) {
        return PassResponse.of(passes.issue(id, b.fullName(), b.phone(), b.email(), b.admits() == null ? 1 : b.admits()));
    }

    @DeleteMapping("/api/passes/{id}")
    @Operation(summary = "Revoke an unused pass")
    public ResponseEntity<Void> revoke(@PathVariable UUID id) {
        passes.revoke(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping(value = "/api/passes/{id}/qr.svg", produces = "image/svg+xml")
    @Operation(summary = "The pass's QR code (SVG)")
    public ResponseEntity<String> qr(@PathVariable UUID id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(QrCodes.svg(passes.load(id).qrPayload()));
    }

    @PostMapping("/api/passes/check-in")
    @Operation(summary = "Scan at the door: QR payload or typed code (409 BR-11 if used, revoked, or not today)")
    public CheckInResponse checkIn(@Valid @RequestBody CheckInBody b) {
        var result = passes.checkIn(b.scanned());
        return new CheckInResponse(result.pass().getGuestName(), result.pass().getAdmits(), result.event().getName(),
                result.pass().getCode(), result.pass().getCheckedInAt());
    }
}
