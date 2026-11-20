package com.werkhaus.velvet.event.service;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.common.security.CurrentUser;
import com.werkhaus.velvet.event.client.VenueClient;
import com.werkhaus.velvet.event.domain.Event;
import com.werkhaus.velvet.event.domain.GenderRule;
import com.werkhaus.velvet.event.repository.EventRepository;
import com.werkhaus.velvet.event.repository.PassRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EventService {

    private final EventRepository events;
    private final PassRepository passes;
    private final VenueClient venues;
    private final CurrentUser currentUser;
    private final Clock clock;

    public EventService(EventRepository events, PassRepository passes, VenueClient venues, CurrentUser currentUser, Clock clock) {
        this.events = events;
        this.passes = passes;
        this.venues = venues;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    /** Upcoming events at a venue (from today, venue-local). */
    @Transactional(readOnly = true)
    public List<Event> upcoming(UUID venueId) {
        VenueClient.Venue venue = venues.venue(venueId); // org + assignment checked by venue-service
        LocalDate today = LocalDate.now(clock.withZone(ZoneId.of(venue.policy().timezone())));
        return events.findByOrganizationIdAndVenueIdAndEventDateGreaterThanEqualOrderByStartsAt(org(), venueId, today.minusDays(1));
    }

    /** Remote venue lookup first; nothing is written if venue-service is down. */
    @Transactional
    public Event create(UUID venueId, String name, String description, LocalDate date, LocalTime start, LocalTime end, int capacity) {
        VenueClient.Venue venue = venues.venue(venueId);
        if (!venue.active()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, null, Map.of("venueId", "venue is archived"));
        }
        if (start.equals(end)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, null, Map.of("endTime", "must differ from startTime"));
        }
        LocalDate today = LocalDate.now(clock.withZone(ZoneId.of(venue.policy().timezone())));
        if (date.isBefore(today)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, null, Map.of("date", "cannot be in the past"));
        }
        Event event = new Event(org(), venueId, venue.name(), name.trim(), description, date, start, end,
                venue.policy().timezone(), capacity, currentUser.principal().userId());
        while (events.existsBySlug(event.getSlug())) {
            event.regenerateSlug();
        }
        return events.save(event);
    }

    /** The public page, for anyone with the link. Unpublished events don't exist publicly. */
    @Transactional(readOnly = true)
    public Event publicEvent(String slug) {
        return events.findBySlug(slug == null ? "" : slug).filter(Event::isPublished)
                .orElseThrow(() -> ApiException.notFound("Event", slug));
    }

    @Transactional(readOnly = true)
    public Event get(UUID id) {
        Event e = events.findByIdAndOrganizationId(id, org()).orElseThrow(() -> ApiException.notFound("Event", id));
        if (!currentUser.principal().canAccessVenue(e.getVenueId())) {
            throw ApiException.forbidden("This event is at a venue you are not assigned to");
        }
        return e;
    }

    @Transactional
    public Event update(UUID id, String name, String description, Integer capacity) {
        return update(id, name, description, capacity, null, null, null, null);
    }

    @Transactional
    public Event update(UUID id, String name, String description, Integer capacity, Boolean published,
                        Boolean requiresApproval, Integer maxGroupSize, String houseRules) {
        return update(id, name, description, capacity, published, requiresApproval, maxGroupSize, houseRules, null, null, null);
    }

    @Transactional
    public Event update(UUID id, String name, String description, Integer capacity, Boolean published,
                        Boolean requiresApproval, Integer maxGroupSize, String houseRules, String currency, Integer minAge,
                        GenderRule genderRule) {
        Event e = get(id);
        e.update(name == null ? null : name.trim(), description, capacity, passes.admitsIssued(id));
        e.configurePage(published, requiresApproval, maxGroupSize, houseRules);
        e.configureRules(currency, minAge, genderRule);
        return events.save(e);
    }

    @Transactional
    public Event cancel(UUID id) {
        Event e = get(id);
        e.cancel();
        return events.save(e);
    }

    public int admitsIssued(UUID eventId) {
        return passes.admitsIssued(eventId);
    }

    public int admitted(UUID eventId) {
        return passes.admitted(eventId);
    }

    private UUID org() {
        return currentUser.organizationId();
    }
}
