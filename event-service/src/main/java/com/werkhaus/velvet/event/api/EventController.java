package com.werkhaus.velvet.event.api;

import com.werkhaus.velvet.event.api.dto.EventDtos.CheckInBody;
import com.werkhaus.velvet.event.api.dto.EventDtos.CheckInResponse;
import com.werkhaus.velvet.event.api.dto.EventDtos.CreateEventBody;
import com.werkhaus.velvet.event.api.dto.EventDtos.EventResponse;
import com.werkhaus.velvet.event.api.dto.EventDtos.IssuePassBody;
import com.werkhaus.velvet.event.api.dto.EventDtos.PassResponse;
import com.werkhaus.velvet.event.api.dto.EventDtos.UpdateEventBody;
import com.werkhaus.velvet.event.api.dto.RequestDtos.AdmitBody;
import com.werkhaus.velvet.event.api.dto.RequestDtos.DoorPassResponse;
import com.werkhaus.velvet.event.api.dto.RequestDtos.PaymentBody;
import com.werkhaus.velvet.event.api.dto.RequestDtos.RejectBody;
import com.werkhaus.velvet.event.api.dto.RequestDtos.RequestResponse;
import com.werkhaus.velvet.event.domain.Event;
import com.werkhaus.velvet.event.domain.EventRequestStatus;
import com.werkhaus.velvet.event.service.EventService;
import com.werkhaus.velvet.event.service.RequestService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Events and passes. ADMIN creates, configures (public page) and cancels events; ADMIN and AGENT
 * (assigned venues) decide on guest requests, issue and revoke passes, and work the door.
 */
@RestController
@PreAuthorize("hasAnyRole('ADMIN','AGENT','SUPER_ADMIN')")
@Tag(name = "Events & passes")
public class EventController {

    private static final String ADMIN = "hasAnyRole('ADMIN','SUPER_ADMIN')";

    private final EventService events;
    private final PassService passes;
    private final RequestService requests;

    public EventController(EventService events, PassService passes, RequestService requests) {
        this.events = events;
        this.passes = passes;
        this.requests = requests;
    }

    private EventResponse view(Event e) {
        return EventResponse.of(e, events.admitsIssued(e.getId()), events.admitted(e.getId()), requests.pending(e.getId()));
    }

    @GetMapping("/api/venues/{venueId}/events")
    @PreAuthorize("@venueAccess.canAccess(#venueId)")
    @Operation(summary = "Upcoming events at a venue")
    public List<EventResponse> list(@PathVariable UUID venueId) {
        return events.upcoming(venueId).stream().map(this::view).toList();
    }

    @PostMapping("/api/venues/{venueId}/events")
    @PreAuthorize(ADMIN)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create an event (times venue-local HH:mm; an end before the start runs past midnight)")
    public EventResponse create(@PathVariable UUID venueId, @Valid @RequestBody CreateEventBody b) {
        return view(events.create(venueId, b.name(), b.description(), b.date(), b.startTime(), b.endTime(), b.capacity()));
    }

    @GetMapping("/api/events/{id}")
    public EventResponse get(@PathVariable UUID id) {
        return view(events.get(id));
    }

    @PatchMapping("/api/events/{id}")
    @PreAuthorize(ADMIN)
    @Operation(summary = "Edit an event and its public page (published, approval, group size, house rules)")
    public EventResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateEventBody b) {
        return view(events.update(id, b.name(), b.description(), b.capacity(), b.published(), b.requiresApproval(),
                b.maxGroupSize(), b.houseRules(), b.currency(), b.minAge(), b.genderRule()));
    }

    @PostMapping("/api/events/{id}/cancel")
    @PreAuthorize(ADMIN)
    @Operation(summary = "Cancel the event: its passes stop working")
    public EventResponse cancel(@PathVariable UUID id) {
        return view(events.cancel(id));
    }

    @GetMapping("/api/events/{id}/passes")
    public List<PassResponse> passes(@PathVariable UUID id) {
        return passes.forEvent(id).stream().map(PassResponse::of).toList();
    }

    @PostMapping("/api/events/{id}/passes")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Issue a pass to a guest (one live pass per guest; 409 when the event is full)")
    public PassResponse issue(@PathVariable UUID id, @Valid @RequestBody IssuePassBody b) {
        return PassResponse.of(passes.issue(id, b.fullName(), b.phone(), b.email(), b.admits() == null ? 1 : b.admits(), b.ticketTypeId()));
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
    @Operation(summary = "One-step scan: admits everyone left on the pass (409 BR-11 if used, revoked, or not today)")
    public CheckInResponse checkIn(@Valid @RequestBody CheckInBody b) {
        var result = passes.checkIn(b.scanned());
        return new CheckInResponse(result.pass().getGuestName(), result.pass().getAdmits(), result.pass().getAdmitted(),
                result.event().getName(), result.pass().getCode(), result.pass().getCheckedInAt());
    }

    @PostMapping("/api/passes/lookup")
    @Operation(summary = "Door step 1: who is this pass for and can they come in now (404 if no pass has this code)")
    public DoorPassResponse lookup(@Valid @RequestBody CheckInBody b) {
        return DoorPassResponse.of(passes.lookup(b.scanned()));
    }

    @PostMapping("/api/passes/{id}/admit")
    @Operation(summary = "Door step 2: let in some or all of the people on a pass (409 BR-11 if more than it has left)")
    public DoorPassResponse admit(@PathVariable UUID id, @Valid @RequestBody AdmitBody b) {
        return DoorPassResponse.of(passes.admit(id, b.men(), b.women()));
    }

    // ---- requests from the public page --------------------------------------------------------

    @GetMapping("/api/events/{id}/requests")
    @Operation(summary = "Requests for an event, oldest first (optionally one status)")
    public List<RequestResponse> requests(@PathVariable UUID id, @RequestParam(required = false) EventRequestStatus status) {
        return requests.forEvent(id, status).stream().map(RequestResponse::of).toList();
    }

    @PostMapping("/api/event-requests/{id}/approve")
    @Operation(summary = "Approve: everyone in the group gets a pass and the host is emailed (409 if full or already decided; 403 BR-06 blacklisted)")
    public RequestResponse approve(@PathVariable UUID id) {
        return RequestResponse.of(requests.approve(id));
    }

    @PostMapping("/api/event-requests/{id}/payment")
    @Operation(summary = "Pay at the door: mark a group paid (or undo it)")
    public RequestResponse payment(@PathVariable UUID id, @Valid @RequestBody PaymentBody b) {
        return RequestResponse.of(requests.payment(id, b.paid()));
    }

    @PostMapping("/api/event-requests/{id}/reject")
    @Operation(summary = "Reject a waiting request; the host is emailed (with the reason, if given)")
    public RequestResponse reject(@PathVariable UUID id, @Valid @RequestBody(required = false) RejectBody b) {
        return RequestResponse.of(requests.reject(id, b == null ? null : b.reason()));
    }
}
