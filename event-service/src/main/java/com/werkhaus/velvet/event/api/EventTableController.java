package com.werkhaus.velvet.event.api;

import com.werkhaus.velvet.event.api.dto.TableDtos.AssignTableBody;
import com.werkhaus.velvet.event.api.dto.TableDtos.EventTableResponse;
import com.werkhaus.velvet.event.service.EventTableService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Event tables", description = "Event night on the floor plan: groups at tables")
@PreAuthorize("hasAnyRole('ADMIN','AGENT','SUPER_ADMIN')")
public class EventTableController {

    private final EventTableService tables;

    public EventTableController(EventTableService tables) {
        this.tables = tables;
    }

    @GetMapping("/api/events/{id}/tables")
    @Operation(summary = "Tables given to this event's groups")
    public List<EventTableResponse> forEvent(@PathVariable UUID id) {
        return tables.forEvent(id).stream().map(EventTableResponse::of).toList();
    }

    @PutMapping("/api/events/{id}/tables/{tableId}")
    @Operation(summary = "Give a table to a group (409 if another group has it tonight)")
    public EventTableResponse assign(@PathVariable UUID id, @PathVariable UUID tableId, @RequestBody AssignTableBody b) {
        return EventTableResponse.of(tables.assign(id, tableId, b.requestId(), b.passId()));
    }

    @DeleteMapping("/api/events/{id}/tables/{tableId}")
    @Operation(summary = "Free a table for this event")
    public ResponseEntity<Void> free(@PathVariable UUID id, @PathVariable UUID tableId) {
        tables.free(id, tableId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/venues/{venueId}/events/tables")
    @PreAuthorize("@venueAccess.canAccess(#venueId)")
    @Operation(summary = "Event groups at this venue's tables for a service date (for the Tables screen)")
    public List<EventTableResponse> forVenue(@PathVariable UUID venueId,
                                             @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return tables.forVenue(venueId, date).stream().map(EventTableResponse::of).toList();
    }
}
