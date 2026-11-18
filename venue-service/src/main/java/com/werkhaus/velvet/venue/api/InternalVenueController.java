package com.werkhaus.velvet.venue.api;

import com.werkhaus.velvet.common.security.CurrentUser;
import com.werkhaus.velvet.venue.api.dto.InternalDtos.Ownership;
import com.werkhaus.velvet.venue.api.dto.InternalDtos.VenueSnapshot;
import com.werkhaus.velvet.venue.domain.Area;
import com.werkhaus.velvet.venue.repository.AreaRepository;
import com.werkhaus.velvet.venue.repository.DiningTableRepository;
import com.werkhaus.velvet.venue.repository.VenueRepository;
import com.werkhaus.velvet.venue.service.ScheduleService;
import com.werkhaus.velvet.venue.service.VenueService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Service-to-service endpoints. The gateway never routes /internal/**; callers forward the user's
 * token, so every answer is scoped to the caller's organization exactly like the public API.
 */
@Hidden
@RestController
@RequestMapping("/internal/venues")
public class InternalVenueController {

    private final VenueRepository venues;
    private final VenueService venueService;
    private final ScheduleService schedule;
    private final DiningTableRepository tables;
    private final AreaRepository areas;
    private final CurrentUser currentUser;

    public InternalVenueController(VenueRepository venues, VenueService venueService, ScheduleService schedule,
                                   DiningTableRepository tables, AreaRepository areas, CurrentUser currentUser) {
        this.venues = venues;
        this.venueService = venueService;
        this.schedule = schedule;
        this.tables = tables;
        this.areas = areas;
        this.currentUser = currentUser;
    }

    /** Which of these IDs are venues of the caller's organization (identity: before assigning agents). */
    @PostMapping("/ownership")
    public Ownership ownership(@Valid @RequestBody Ownership request) {
        if (request.venueIds().isEmpty()) {
            return new Ownership(java.util.Set.of());
        }
        return new Ownership(venues.findOwnedIds(currentUser.organizationId(), request.venueIds()));
    }

    /** reservation-service: policy, slots and tables for one service date, in one round trip. */
    @GetMapping("/{venueId}/snapshot")
    @Transactional(readOnly = true)
    public VenueSnapshot snapshot(@PathVariable UUID venueId,
                                  @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        var venue = venueService.get(venueId);
        Map<UUID, String> areaNames = areas.findByVenueIdOrderBySortOrderAscNameAsc(venue.getId()).stream()
                .collect(Collectors.toMap(Area::getId, Area::getName));
        return VenueSnapshot.of(schedule.dayFor(venue, date), schedule.today(venue),
                tables.findByVenueIdAndActiveTrueOrderBySortOrderAscLabelAsc(venue.getId()), areaNames);
    }
}
