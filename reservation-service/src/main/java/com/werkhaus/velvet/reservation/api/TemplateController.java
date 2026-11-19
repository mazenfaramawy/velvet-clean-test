package com.werkhaus.velvet.reservation.api;

import com.werkhaus.velvet.reservation.api.dto.ReservationDtos.TemplateBody;
import com.werkhaus.velvet.reservation.api.dto.ReservationDtos.TemplateResponse;
import com.werkhaus.velvet.reservation.api.dto.ReservationDtos.TemplateUpdateBody;
import com.werkhaus.velvet.reservation.service.TemplateService;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Cancellation messages: admins write, agents choose from the list. */
@RestController
@RequestMapping("/api/message-templates")
@PreAuthorize("hasAnyRole('ADMIN','AGENT','SUPER_ADMIN')")
@Tag(name = "Message templates")
public class TemplateController {

    private static final String ADMIN = "hasAnyRole('ADMIN','SUPER_ADMIN')";

    private final TemplateService templates;

    public TemplateController(TemplateService templates) {
        this.templates = templates;
    }

    @GetMapping
    @Operation(summary = "Active templates (optionally those usable at one venue)")
    public List<TemplateResponse> list(@RequestParam(required = false) UUID venueId,
                                       @RequestParam(defaultValue = "false") boolean includeInactive) {
        return templates.list(venueId, includeInactive).stream().map(TemplateResponse::of).toList();
    }

    @PostMapping
    @PreAuthorize(ADMIN)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Placeholders: {{guestName}} {{venueName}} {{date}} {{time}} {{slotName}} {{partySize}} {{bookingCode}}")
    public TemplateResponse create(@Valid @RequestBody TemplateBody b) {
        return TemplateResponse.of(templates.create(b.venueId(), b.title(), b.subject(), b.body()));
    }

    @PatchMapping("/{id}")
    @PreAuthorize(ADMIN)
    public TemplateResponse update(@PathVariable UUID id, @Valid @RequestBody TemplateUpdateBody b) {
        return TemplateResponse.of(templates.update(id, b.title(), b.subject(), b.body(), b.active()));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize(ADMIN)
    @Operation(summary = "Deactivate (kept for the history of past cancellations)")
    public ResponseEntity<Void> deactivate(@PathVariable UUID id) {
        templates.deactivate(id);
        return ResponseEntity.noContent().build();
    }
}
