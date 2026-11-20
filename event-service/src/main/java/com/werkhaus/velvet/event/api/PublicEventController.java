package com.werkhaus.velvet.event.api;

import com.werkhaus.velvet.event.api.dto.RequestDtos.PublicEventResponse;
import com.werkhaus.velvet.event.api.dto.RequestDtos.PublicPassResponse;
import com.werkhaus.velvet.event.api.dto.RequestDtos.PublicPerson;
import com.werkhaus.velvet.event.api.dto.RequestDtos.PublicRequestBody;
import com.werkhaus.velvet.event.api.dto.RequestDtos.PublicRequestResponse;
import com.werkhaus.velvet.event.api.dto.RequestDtos.PublicTicketType;
import com.werkhaus.velvet.event.api.dto.RequestDtos.UnlockedTicket;
import com.werkhaus.velvet.event.domain.Event;
import com.werkhaus.velvet.event.service.EventService;
import com.werkhaus.velvet.event.service.PassService;
import com.werkhaus.velvet.event.service.QrCodes;
import com.werkhaus.velvet.event.service.RequestService;
import com.werkhaus.velvet.event.service.TicketService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.Clock;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** No login. An event's public page, requests from it, and each guest's own pass. Rate-limited at the gateway. */
@RestController
@Tag(name = "Public events")
public class PublicEventController {

    private final EventService events;
    private final RequestService requests;
    private final PassService passes;
    private final TicketService tickets;
    private final Clock clock;

    public PublicEventController(EventService events, RequestService requests, PassService passes, TicketService tickets, Clock clock) {
        this.events = events;
        this.tickets = tickets;
        this.requests = requests;
        this.passes = passes;
        this.clock = clock;
    }

    @GetMapping("/api/public/events/{slug}")
    @Operation(summary = "A published event's page (404 if not published)")
    public PublicEventResponse event(@PathVariable String slug) {
        Event e = events.publicEvent(slug);
        return PublicEventResponse.of(e, e.takesRequests(clock.instant()), requests.placesLeft(e), tickets.publicTypes(e));
    }

    @GetMapping("/api/public/events/{slug}/passcodes/{code}")
    @Operation(summary = "\"I have a passcode\": the hidden ticket type it unlocks (404 if wrong, switched off or used up)")
    public UnlockedTicket unlock(@PathVariable String slug, @PathVariable String code) {
        return new UnlockedTicket(PublicTicketType.of(tickets.unlock(events.publicEvent(slug), code)));
    }

    @PostMapping("/api/public/events/{slug}/requests")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Request places for a named group (PENDING, or APPROVED with passes if the event doesn't need approval)",
            description = "400 validation/BR-12 · 403 BR-06 · 409 full, closed, or this phone already has a request")
    public PublicRequestResponse request(@PathVariable String slug, @Valid @RequestBody PublicRequestBody b) {
        List<RequestService.Person> guests = b.guests() == null ? List.of() : b.guests().stream()
                .map((PublicPerson p) -> new RequestService.Person(p.fullName(), p.phone(), p.email(), p.gender(), p.ticketTypeId())).toList();
        var view = requests.submit(slug, new RequestService.Submission(
                new RequestService.Person(b.fullName(), b.phone(), b.email(), b.gender(), b.ticketTypeId()), guests, b.note(),
                b.passcode(), Boolean.TRUE.equals(b.ageConfirmed())));
        return PublicRequestResponse.of(view, events.publicEvent(slug));
    }

    @GetMapping("/api/public/passes/{token}")
    @Operation(summary = "A guest's own pass (the token from their email link)")
    public ResponseEntity<PublicPassResponse> pass(@PathVariable String token) {
        var p = passes.publicPass(token);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(PublicPassResponse.of(p.pass(), p.event()));
    }

    @GetMapping(value = "/api/public/passes/{token}/qr.svg", produces = "image/svg+xml")
    @Operation(summary = "A guest's own pass as a QR code (SVG)")
    public ResponseEntity<String> qr(@PathVariable String token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(QrCodes.svg(passes.publicPass(token).pass().qrPayload()));
    }
}
