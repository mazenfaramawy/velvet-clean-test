package com.werkhaus.velvet.venue.api;

import static com.werkhaus.velvet.venue.api.VenueController.ADMIN;
import static com.werkhaus.velvet.venue.api.VenueController.CAN_SEE_VENUE;

import com.werkhaus.velvet.venue.api.dto.ScheduleDtos.BlackoutRequest;
import com.werkhaus.velvet.venue.api.dto.ScheduleDtos.BlackoutResponse;
import com.werkhaus.velvet.venue.api.dto.ScheduleDtos.DayScheduleResponse;
import com.werkhaus.velvet.venue.api.dto.ScheduleDtos.SlotRequest;
import com.werkhaus.velvet.venue.api.dto.ScheduleDtos.SlotResponse;
import com.werkhaus.velvet.venue.api.dto.ScheduleDtos.SlotUpdateRequest;
import com.werkhaus.velvet.venue.service.ScheduleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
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

@RestController
@RequestMapping("/api/venues/{venueId}")
@Tag(name = "Slots & blackout dates")
public class ScheduleController {

    private final ScheduleService schedule;

    public ScheduleController(ScheduleService schedule) {
        this.schedule = schedule;
    }

    @GetMapping("/slots")
    @PreAuthorize(CAN_SEE_VENUE)
    @Operation(summary = "Weekly slot definitions")
    public List<SlotResponse> slots(@PathVariable UUID venueId) {
        return schedule.slots(venueId).stream().map(SlotResponse::of).toList();
    }

    @PostMapping("/slots")
    @PreAuthorize(ADMIN)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a slot (409 if it overlaps another active slot)",
            description = "Times are venue-local HH:mm. endTime ≤ startTime means the slot ends the next day.")
    public SlotResponse createSlot(@PathVariable UUID venueId, @Valid @RequestBody SlotRequest b) {
        return SlotResponse.of(schedule.createSlot(venueId, b.name(), b.weekdays(), b.startTime(), b.endTime(),
                b.capacityOverride(), b.sortOrder()));
    }

    @PatchMapping("/slots/{slotId}")
    @PreAuthorize(ADMIN)
    @Operation(summary = "Change a slot (applies to bookings made from now on)")
    public SlotResponse updateSlot(@PathVariable UUID venueId, @PathVariable UUID slotId,
                                   @Valid @RequestBody SlotUpdateRequest b) {
        return SlotResponse.of(schedule.updateSlot(venueId, slotId, b.name(), b.weekdays(), b.startTime(), b.endTime(),
                b.capacityOverride(), b.sortOrder()));
    }

    @DeleteMapping("/slots/{slotId}")
    @PreAuthorize(ADMIN)
    @Operation(summary = "Archive a slot (stops new bookings; existing reservations keep it)")
    public ResponseEntity<Void> archiveSlot(@PathVariable UUID venueId, @PathVariable UUID slotId) {
        schedule.archiveSlot(venueId, slotId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/slots/{slotId}/restore")
    @PreAuthorize(ADMIN)
    public SlotResponse restoreSlot(@PathVariable UUID venueId, @PathVariable UUID slotId) {
        return SlotResponse.of(schedule.restoreSlot(venueId, slotId));
    }

    @GetMapping("/schedule")
    @PreAuthorize(CAN_SEE_VENUE)
    @Operation(summary = "Slots running on a date, with real start/end instants (blackouts applied)")
    public DayScheduleResponse day(@PathVariable UUID venueId,
                                   @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return DayScheduleResponse.of(schedule.dayFor(venueId, date));
    }

    @GetMapping("/blackout-dates")
    @PreAuthorize(CAN_SEE_VENUE)
    public List<BlackoutResponse> blackouts(@PathVariable UUID venueId) {
        return schedule.upcomingBlackouts(venueId).stream().map(BlackoutResponse::of).toList();
    }

    @PostMapping("/blackout-dates")
    @PreAuthorize(ADMIN)
    @ResponseStatus(HttpStatus.CREATED)
    public BlackoutResponse addBlackout(@PathVariable UUID venueId, @Valid @RequestBody BlackoutRequest b) {
        return BlackoutResponse.of(schedule.addBlackout(venueId, b.date(), b.reason()));
    }

    @DeleteMapping("/blackout-dates/{blackoutId}")
    @PreAuthorize(ADMIN)
    public ResponseEntity<Void> removeBlackout(@PathVariable UUID venueId, @PathVariable UUID blackoutId) {
        schedule.removeBlackout(venueId, blackoutId);
        return ResponseEntity.noContent().build();
    }
}
