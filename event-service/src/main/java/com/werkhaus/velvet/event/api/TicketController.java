package com.werkhaus.velvet.event.api;

import com.werkhaus.velvet.event.api.dto.TicketDtos.CreatePasscodeBody;
import com.werkhaus.velvet.event.api.dto.TicketDtos.CreateTicketTypeBody;
import com.werkhaus.velvet.event.api.dto.TicketDtos.PasscodeResponse;
import com.werkhaus.velvet.event.api.dto.TicketDtos.TicketTypeResponse;
import com.werkhaus.velvet.event.api.dto.TicketDtos.UpdatePasscodeBody;
import com.werkhaus.velvet.event.api.dto.TicketDtos.UpdateTicketTypeBody;
import com.werkhaus.velvet.event.service.DashboardService;
import com.werkhaus.velvet.event.service.TicketService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Ticket types, passcodes and the event dashboard. ADMIN sets up tickets and codes; ADMIN and
 * AGENT (assigned venues) see them and the numbers.
 */
@RestController
@PreAuthorize("hasAnyRole('ADMIN','AGENT','SUPER_ADMIN')")
@Tag(name = "Tickets & dashboard")
public class TicketController {

    private static final String ADMIN = "hasAnyRole('ADMIN','SUPER_ADMIN')";

    private final TicketService tickets;
    private final DashboardService dashboard;

    public TicketController(TicketService tickets, DashboardService dashboard) {
        this.tickets = tickets;
        this.dashboard = dashboard;
    }

    @GetMapping("/api/events/{id}/ticket-types")
    @Operation(summary = "An event's ticket types, with how many of each are given out")
    public List<TicketTypeResponse> types(@PathVariable UUID id) {
        return tickets.types(id).stream().map(TicketTypeResponse::of).toList();
    }

    @PostMapping("/api/events/{id}/ticket-types")
    @PreAuthorize(ADMIN)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a ticket type (price 0 = free of charge; hidden = passcode only)")
    public TicketTypeResponse createType(@PathVariable UUID id, @Valid @RequestBody CreateTicketTypeBody b) {
        return TicketTypeResponse.of(tickets.create(id, b.name(), b.description(), b.price(), b.capacity(), b.maxPerRequest(), b.hidden()));
    }

    @PatchMapping("/api/ticket-types/{id}")
    @PreAuthorize(ADMIN)
    @Operation(summary = "Edit or switch off a ticket type (409 changing the price once tickets are given out)")
    public TicketTypeResponse updateType(@PathVariable UUID id, @Valid @RequestBody UpdateTicketTypeBody b) {
        return TicketTypeResponse.of(tickets.update(id, b.name(), b.description(), b.price(), b.capacity(), b.maxPerRequest(),
                b.hidden(), b.active()));
    }

    @GetMapping("/api/events/{id}/passcodes")
    @Operation(summary = "An event's passcodes, with how often each was used")
    public List<PasscodeResponse> passcodes(@PathVariable UUID id) {
        return tickets.passcodes(id).stream().map(PasscodeResponse::of).toList();
    }

    @PostMapping("/api/events/{id}/passcodes")
    @PreAuthorize(ADMIN)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a passcode that unlocks one ticket type (409 if the event already has this code)")
    public PasscodeResponse createPasscode(@PathVariable UUID id, @Valid @RequestBody CreatePasscodeBody b) {
        return PasscodeResponse.of(tickets.createPasscode(id, b.ticketTypeId(), b.code(), b.note(), b.maxUses()));
    }

    @PatchMapping("/api/passcodes/{id}")
    @PreAuthorize(ADMIN)
    @Operation(summary = "Edit a passcode's note or limit, or switch it off")
    public PasscodeResponse updatePasscode(@PathVariable UUID id, @Valid @RequestBody UpdatePasscodeBody b) {
        return PasscodeResponse.of(tickets.updatePasscode(id, b.note(), b.maxUses(), b.active()));
    }

    @GetMapping("/api/events/{id}/dashboard")
    @Operation(summary = "Confirmed (paid / free), waiting for approval or payment, sales, inside, by ticket type and gender")
    public DashboardService.Dashboard dashboard(@PathVariable UUID id) {
        return dashboard.forEvent(id);
    }
}
