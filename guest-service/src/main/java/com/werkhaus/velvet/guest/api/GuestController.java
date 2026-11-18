package com.werkhaus.velvet.guest.api;

import com.werkhaus.velvet.common.web.PageResponse;
import com.werkhaus.velvet.guest.api.dto.GuestDtos.AuditEntryResponse;
import com.werkhaus.velvet.guest.api.dto.GuestDtos.BlacklistRequest;
import com.werkhaus.velvet.guest.api.dto.GuestDtos.CategoryAssignment;
import com.werkhaus.velvet.guest.api.dto.GuestDtos.CreateGuestRequest;
import com.werkhaus.velvet.guest.api.dto.GuestDtos.GuestResponse;
import com.werkhaus.velvet.guest.api.dto.GuestDtos.NoteRequest;
import com.werkhaus.velvet.guest.api.dto.GuestDtos.NoteResponse;
import com.werkhaus.velvet.guest.api.dto.GuestDtos.TagAssignment;
import com.werkhaus.velvet.guest.api.dto.GuestDtos.UnblacklistRequest;
import com.werkhaus.velvet.guest.api.dto.GuestDtos.UpdateGuestRequest;
import com.werkhaus.velvet.guest.service.GuestService;
import com.werkhaus.velvet.guest.service.NoteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Guest profiles: ADMIN and AGENT read/edit, label and annotate; only ADMIN blacklists. */
@RestController
@RequestMapping("/api/guests")
@PreAuthorize("hasAnyRole('ADMIN','AGENT','SUPER_ADMIN')")
@Tag(name = "Guests")
public class GuestController {

    private static final String ADMIN = "hasAnyRole('ADMIN','SUPER_ADMIN')";

    private final GuestService guests;
    private final NoteService notes;

    public GuestController(GuestService guests, NoteService notes) {
        this.guests = guests;
        this.notes = notes;
    }

    @GetMapping
    @Operation(summary = "Search guests by name or phone, category, label or blacklist")
    public PageResponse<GuestResponse> search(@RequestParam(required = false) String q,
                                              @RequestParam(required = false) UUID categoryId,
                                              @RequestParam(required = false) UUID tagId,
                                              @RequestParam(required = false) Boolean blacklisted,
                                              @PageableDefault(size = 25) Pageable pageable) {
        return PageResponse.of(guests.search(q, categoryId, tagId, blacklisted, pageable), GuestResponse::of);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a profile (409 with errors.guestId if the phone is already known)")
    public GuestResponse create(@Valid @RequestBody CreateGuestRequest b) {
        return GuestResponse.of(guests.create(b.fullName(), b.phone(), b.email(), b.categoryId()));
    }

    @GetMapping("/{id}")
    public GuestResponse get(@PathVariable UUID id) {
        return GuestResponse.of(guests.get(id));
    }

    @PatchMapping("/{id}")
    public GuestResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateGuestRequest b) {
        return GuestResponse.of(guests.update(id, b.fullName(), b.phone(), b.email()));
    }

    @PutMapping("/{id}/category")
    @Operation(summary = "Set or clear (null) the guest's category")
    public GuestResponse category(@PathVariable UUID id, @RequestBody CategoryAssignment b) {
        return GuestResponse.of(guests.setCategory(id, b.categoryId()));
    }

    @PutMapping("/{id}/tags")
    @Operation(summary = "Replace the guest's labels")
    public GuestResponse tags(@PathVariable UUID id, @Valid @RequestBody TagAssignment b) {
        return GuestResponse.of(guests.replaceTags(id, b.tagIds()));
    }

    @PutMapping("/{id}/tags/{tagId}")
    @Operation(summary = "Add one label")
    public GuestResponse addTag(@PathVariable UUID id, @PathVariable UUID tagId) {
        return GuestResponse.of(guests.addTag(id, tagId));
    }

    @DeleteMapping("/{id}/tags/{tagId}")
    @Operation(summary = "Remove one label")
    public GuestResponse removeTag(@PathVariable UUID id, @PathVariable UUID tagId) {
        return GuestResponse.of(guests.removeTag(id, tagId));
    }

    @PostMapping("/{id}/blacklist")
    @PreAuthorize(ADMIN)
    @Operation(summary = "Blacklist: future requests are declined automatically (BR-06)")
    public GuestResponse blacklist(@PathVariable UUID id, @Valid @RequestBody BlacklistRequest b) {
        return GuestResponse.of(guests.blacklist(id, b.reason()).value());
    }

    @DeleteMapping("/{id}/blacklist")
    @PreAuthorize(ADMIN)
    public GuestResponse unblacklist(@PathVariable UUID id, @Valid @RequestBody(required = false) UnblacklistRequest b) {
        return GuestResponse.of(guests.unblacklist(id, b == null ? null : b.reason()).value());
    }

    @GetMapping("/{id}/audit")
    @Operation(summary = "Blacklist history (manual and automatic)")
    public List<AuditEntryResponse> audit(@PathVariable UUID id) {
        return guests.auditTrail(id).stream().map(AuditEntryResponse::of).toList();
    }

    @GetMapping("/{id}/notes")
    public List<NoteResponse> notes(@PathVariable UUID id) {
        return notes.list(id).stream().map(NoteResponse::of).toList();
    }

    @PostMapping("/{id}/notes")
    @ResponseStatus(HttpStatus.CREATED)
    public NoteResponse addNote(@PathVariable UUID id, @Valid @RequestBody NoteRequest b) {
        return NoteResponse.of(notes.add(id, b.body()));
    }

    @DeleteMapping("/{id}/notes/{noteId}")
    @Operation(summary = "Delete a note (its author, or an admin)")
    public ResponseEntity<Void> deleteNote(@PathVariable UUID id, @PathVariable UUID noteId) {
        notes.delete(id, noteId);
        return ResponseEntity.noContent().build();
    }
}
