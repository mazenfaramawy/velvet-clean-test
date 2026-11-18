package com.werkhaus.velvet.venue.service;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.venue.client.IdentityClient.PublicOrganization;
import com.werkhaus.velvet.venue.domain.Venue;
import com.werkhaus.velvet.venue.repository.VenueRepository;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What the guest-facing booking page may see, addressed by organization + venue slug. */
@Service
public class PublicVenueService {

    private final OrganizationDirectory organizations;
    private final VenueRepository venues;
    private final ScheduleService schedule;

    public PublicVenueService(OrganizationDirectory organizations, VenueRepository venues, ScheduleService schedule) {
        this.organizations = organizations;
        this.venues = venues;
        this.schedule = schedule;
    }

    public record Resolved(PublicOrganization organization, Venue venue) {
    }

    @Transactional(readOnly = true)
    public Resolved resolve(String orgSlug, String venueSlug) {
        PublicOrganization org = organizations.bySlug(orgSlug);
        Venue venue = venues.findByOrganizationIdAndSlugAndActiveTrue(org.id(), venueSlug)
                .orElseThrow(() -> ApiException.notFound("Venue", venueSlug));
        return new Resolved(org, venue);
    }

    /** Slots offered on a date. Dates outside the booking window are rejected with BR-05. */
    @Transactional(readOnly = true)
    public ScheduleService.DaySchedule day(String orgSlug, String venueSlug, LocalDate date) {
        Venue venue = resolve(orgSlug, venueSlug).venue();
        schedule.requireBookable(venue, date);
        return schedule.dayFor(venue, date);
    }
}
