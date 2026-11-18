package com.werkhaus.velvet.venue.service;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.common.security.CurrentUser;
import com.werkhaus.velvet.common.security.VelvetPrincipal;
import com.werkhaus.velvet.venue.domain.Venue;
import com.werkhaus.velvet.venue.repository.VenueRepository;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Venues of the caller's organization. AGENTs only ever see the venues assigned to them;
 * anything outside the organization is "not found".
 */
@Service
public class VenueService {

    public static final String DEFAULT_TIMEZONE = "Africa/Cairo";

    private final VenueRepository venues;
    private final CurrentUser currentUser;

    public VenueService(VenueRepository venues, CurrentUser currentUser) {
        this.venues = venues;
        this.currentUser = currentUser;
    }

    public record NewVenue(String name, String slug, String timezone, int capacity, String description,
                           String address, String phone, Integer bookingWindowDays, Integer noShowGraceMinutes,
                           Boolean autoConfirmHighCaliber) {
    }

    public record Policy(String timezone, int capacity, int bookingWindowDays, int noShowGraceMinutes,
                         boolean autoConfirmHighCaliber) {
    }

    @Transactional(readOnly = true)
    public List<Venue> list() {
        VelvetPrincipal p = currentUser.principal();
        UUID org = currentUser.organizationId();
        return p.isAgent()
                ? venues.findByOrganizationIdAndIdInOrderByName(org, p.venueIds())
                : venues.findByOrganizationIdOrderByName(org);
    }

    /** The venue, if it is in the caller's organization (and assigned, for agents: checked by @PreAuthorize). */
    @Transactional(readOnly = true)
    public Venue get(UUID venueId) {
        return venues.findByIdAndOrganizationId(venueId, currentUser.organizationId())
                .orElseThrow(() -> ApiException.notFound("Venue", venueId));
    }

    @Transactional
    public Venue create(NewVenue v) {
        UUID org = currentUser.organizationId();
        requireFreeSlug(org, v.slug());
        Venue venue = new Venue(org, v.name().trim(), v.slug(), zone(v.timezone()), v.capacity());
        venue.updateDetails(null, null, v.description(), v.address(), v.phone());
        venue.updatePolicy(venue.getTimezone(), v.capacity(),
                v.bookingWindowDays() == null ? 30 : v.bookingWindowDays(),
                v.noShowGraceMinutes() == null ? 15 : v.noShowGraceMinutes(),
                v.autoConfirmHighCaliber() == null || v.autoConfirmHighCaliber());
        return venues.save(venue);
    }

    @Transactional
    public Venue update(UUID venueId, String name, String slug, String description, String address, String phone) {
        Venue venue = get(venueId);
        if (slug != null && !slug.equals(venue.getSlug())) {
            requireFreeSlug(venue.getOrganizationId(), slug);
        }
        venue.updateDetails(name == null ? null : name.trim(), slug, description, address, phone);
        return venue;
    }

    @Transactional
    public Venue updatePolicy(UUID venueId, Policy p) {
        Venue venue = get(venueId);
        venue.updatePolicy(zone(p.timezone()), p.capacity(), p.bookingWindowDays(), p.noShowGraceMinutes(),
                p.autoConfirmHighCaliber());
        return venue;
    }

    /** Archived venues disappear from booking; history stays. */
    @Transactional
    public void archive(UUID venueId) {
        get(venueId).archive();
    }

    @Transactional
    public Venue restore(UUID venueId) {
        Venue venue = get(venueId);
        venue.restore();
        return venue;
    }

    private void requireFreeSlug(UUID org, String slug) {
        if (venues.existsByOrganizationIdAndSlug(org, slug)) {
            throw new ApiException(ErrorCode.CONFLICT, "Another venue already uses this slug", Map.of("slug", "is already taken"));
        }
    }

    static String zone(String timezone) {
        if (timezone == null || timezone.isBlank()) {
            return DEFAULT_TIMEZONE;
        }
        try {
            return ZoneId.of(timezone).getId();
        } catch (DateTimeException e) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, null, Map.of("timezone", "is not a valid IANA time zone"));
        }
    }
}
