package com.werkhaus.velvet.event.domain;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.security.SecureRandom;
import java.text.Normalizer;
import java.time.ZoneId;
import java.util.Locale;
import java.util.UUID;

/**
 * An event at a venue (e.g. "Friday Late"). Times are venue-local; an end time at or before the
 * start means the event runs past midnight. Its date is the venue-local date it starts on.
 */
@Entity
@Table(name = "event")
public class Event extends BaseEntity {

    public static final int DEFAULT_GROUP_SIZE = 6;
    private static final String SLUG_SUFFIX = "abcdefghjkmnpqrstvwxyz23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    /** The public page's address: /e/{slug}. Name-based plus a short random part, unique. */
    @Column(nullable = false, length = 80)
    private String slug;

    /** Only a published event has a public page that takes requests. */
    @Column(nullable = false)
    private boolean published;

    @Column(name = "requires_approval", nullable = false)
    private boolean requiresApproval = true;

    @Column(name = "max_group_size", nullable = false)
    private int maxGroupSize = DEFAULT_GROUP_SIZE;

    @Column(name = "house_rules", length = 2000)
    private String houseRules;

    @Column(nullable = false, length = 3)
    private String currency = "EGP";

    /** 0: all ages. Otherwise guests confirm everyone in their group is at least this old. */
    @Column(name = "min_age", nullable = false)
    private int minAge;

    @Enumerated(EnumType.STRING)
    @Column(name = "gender_rule", nullable = false, length = 16)
    private GenderRule genderRule = GenderRule.NONE;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "venue_id", nullable = false, updatable = false)
    private UUID venueId;

    @Column(name = "venue_name", nullable = false, length = 120)
    private String venueName;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(length = 1000)
    private String description;

    @Column(name = "event_date", nullable = false)
    private LocalDate eventDate;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    @Column(nullable = false, length = 64)
    private String timezone;

    @Column(nullable = false)
    private int capacity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private EventStatus status = EventStatus.ACTIVE;

    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    @Version
    private int version;

    protected Event() {
    }

    public Event(UUID organizationId, UUID venueId, String venueName, String name, String description,
                 LocalDate date, LocalTime start, LocalTime end, String timezone, int capacity, UUID createdBy) {
        this.organizationId = organizationId;
        this.venueId = venueId;
        this.venueName = venueName;
        this.name = name;
        this.description = description;
        this.timezone = timezone;
        this.capacity = capacity;
        this.createdBy = createdBy;
        this.slug = newSlug(name);
        reschedule(date, start, end);
    }

    /** Demo seed only: a readable fixed address. */
    public Event withSlug(String slug) {
        this.slug = slug;
        return this;
    }

    /** Called when the random part collided with another event's address. */
    public void regenerateSlug() {
        this.slug = newSlug(name);
    }

    /** The public page: whether it is live, whether staff approve each request, group size and house rules. */
    public void configurePage(Boolean published, Boolean requiresApproval, Integer maxGroupSize, String houseRules) {
        if (published != null) {
            if (published && status == EventStatus.CANCELLED) {
                throw new ApiException(ErrorCode.CONFLICT, "A cancelled event can't be published");
            }
            this.published = published;
        }
        if (requiresApproval != null) {
            this.requiresApproval = requiresApproval;
        }
        if (maxGroupSize != null) {
            if (maxGroupSize < 1 || maxGroupSize > EventRequest.MAX_PARTY) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, null,
                        java.util.Map.of("maxGroupSize", "must be between 1 and " + EventRequest.MAX_PARTY));
            }
            this.maxGroupSize = maxGroupSize;
        }
        if (houseRules != null) {
            this.houseRules = houseRules.isBlank() ? null : houseRules.strip();
        }
    }

    /** Door rules checked on every request, and the currency ticket prices are in. */
    public void configureRules(String currency, Integer minAge, GenderRule genderRule) {
        if (currency != null) {
            String c = currency.strip().toUpperCase(Locale.ROOT);
            if (!c.matches("[A-Z]{3}")) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, null, java.util.Map.of("currency", "a 3-letter code such as EGP"));
            }
            this.currency = c;
        }
        if (minAge != null) {
            if (minAge < 0 || minAge > 99) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, null, java.util.Map.of("minAge", "between 0 and 99"));
            }
            this.minAge = minAge;
        }
        if (genderRule != null) {
            this.genderRule = genderRule;
        }
    }

    /** The public page takes requests while the event is published, active and not over. */
    public boolean takesRequests(Instant now) {
        return published && status == EventStatus.ACTIVE && now.isBefore(endsAt);
    }

    public static String slugify(String name) {
        String ascii = Normalizer.normalize(name == null ? "" : name, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String base = ascii.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-+|-+$)", "");
        if (base.length() > 60) {
            base = base.substring(0, 60).replaceAll("-+$", "");
        }
        return base.isEmpty() ? "event" : base;
    }

    static String newSlug(String name) {
        StringBuilder suffix = new StringBuilder(4);
        for (int i = 0; i < 4; i++) {
            suffix.append(SLUG_SUFFIX.charAt(RANDOM.nextInt(SLUG_SUFFIX.length())));
        }
        return slugify(name) + "-" + suffix;
    }

    public Event withFixedId(UUID id) {
        assignId(id);
        return this;
    }

    public void reschedule(LocalDate date, LocalTime start, LocalTime end) {
        ZoneId zone = ZoneId.of(timezone);
        this.eventDate = date;
        this.startsAt = date.atTime(start).atZone(zone).toInstant();
        this.endsAt = (end.isAfter(start) ? date : date.plusDays(1)).atTime(end).atZone(zone).toInstant();
    }

    public void update(String name, String description, Integer capacity, int issuedAdmits) {
        if (name != null) {
            this.name = name;
        }
        if (description != null) {
            this.description = description.isBlank() ? null : description;
        }
        if (capacity != null) {
            if (capacity < issuedAdmits) {
                throw new ApiException(ErrorCode.CONFLICT, issuedAdmits + " people already hold passes",
                        java.util.Map.of("capacity", "must be at least " + issuedAdmits));
            }
            this.capacity = capacity;
        }
    }

    public void cancel() {
        if (status == EventStatus.CANCELLED) {
            throw new ApiException(ErrorCode.CONFLICT, "Event is already cancelled");
        }
        status = EventStatus.CANCELLED;
        published = false;
    }

    /**
     * BR-11, date part: a pass works on the event's date (venue-local), and, for events that run
     * past midnight, until the event ends.
     */
    public boolean admitsOn(Instant now) {
        LocalDate today = LocalDate.ofInstant(now, ZoneId.of(timezone));
        return today.equals(eventDate) || (today.equals(eventDate.plusDays(1)) && now.isBefore(endsAt));
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public UUID getVenueId() {
        return venueId;
    }

    public String getVenueName() {
        return venueName;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public LocalDate getEventDate() {
        return eventDate;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getEndsAt() {
        return endsAt;
    }

    public String getTimezone() {
        return timezone;
    }

    public int getCapacity() {
        return capacity;
    }

    public EventStatus getStatus() {
        return status;
    }

    public boolean isActive() {
        return status == EventStatus.ACTIVE;
    }

    public String getSlug() {
        return slug;
    }

    public boolean isPublished() {
        return published;
    }

    public boolean isRequiresApproval() {
        return requiresApproval;
    }

    public int getMaxGroupSize() {
        return maxGroupSize;
    }

    public String getHouseRules() {
        return houseRules;
    }

    public String getCurrency() {
        return currency;
    }

    public int getMinAge() {
        return minAge;
    }

    public GenderRule getGenderRule() {
        return genderRule;
    }
}
