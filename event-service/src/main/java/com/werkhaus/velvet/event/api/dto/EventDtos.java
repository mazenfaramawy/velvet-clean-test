package com.werkhaus.velvet.event.api.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.werkhaus.velvet.event.domain.Event;
import com.werkhaus.velvet.event.domain.EventStatus;
import com.werkhaus.velvet.event.domain.Gender;
import com.werkhaus.velvet.event.domain.GenderRule;
import com.werkhaus.velvet.event.domain.Pass;
import com.werkhaus.velvet.event.domain.PassStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

public final class EventDtos {

    private EventDtos() {
    }

    public record CreateEventBody(
            @NotBlank @Size(min = 2, max = 120) String name,
            @Size(max = 1000) String description,
            @NotNull LocalDate date,
            @NotNull @JsonFormat(pattern = "HH:mm") LocalTime startTime,
            @NotNull @JsonFormat(pattern = "HH:mm") LocalTime endTime,
            @NotNull @Min(1) @Max(20000) Integer capacity) {
    }

    /** Every field optional: only what is sent changes. */
    public record UpdateEventBody(@Size(min = 2, max = 120) String name, @Size(max = 1000) String description,
                                  @Min(1) @Max(20000) Integer capacity, Boolean published, Boolean requiresApproval,
                                  @Min(1) @Max(20) Integer maxGroupSize, @Size(max = 2000) String houseRules,
                                  @Pattern(regexp = "^[A-Za-z]{3}$", message = "a 3-letter code such as EGP") String currency,
                                  @Min(0) @Max(99) Integer minAge, GenderRule genderRule) {
    }

    /**
     * {@code admitsIssued}: places given out (live passes); {@code admitted}: people inside;
     * {@code pendingRequests}: requests waiting for a decision.
     */
    public record EventResponse(UUID id, UUID venueId, String venueName, String name, String description,
                                LocalDate date, Instant startsAt, Instant endsAt, String timezone, int capacity,
                                int admitsIssued, int admitted, long pendingRequests, EventStatus status, String slug,
                                boolean published, boolean requiresApproval, int maxGroupSize, String houseRules,
                                String currency, int minAge, GenderRule genderRule) {
        public static EventResponse of(Event e, int issued, int admitted, long pending) {
            return new EventResponse(e.getId(), e.getVenueId(), e.getVenueName(), e.getName(), e.getDescription(),
                    e.getEventDate(), e.getStartsAt(), e.getEndsAt(), e.getTimezone(), e.getCapacity(), issued, admitted,
                    pending, e.getStatus(), e.getSlug(), e.isPublished(), e.isRequiresApproval(), e.getMaxGroupSize(),
                    e.getHouseRules(), e.getCurrency(), e.getMinAge(), e.getGenderRule());
        }
    }

    public record IssuePassBody(
            @NotBlank @Size(min = 2, max = 120) String fullName,
            @NotBlank @Size(max = 30) String phone,
            @Email @Size(max = 254) String email,
            @Min(1) @Max(20) Integer admits,
            UUID ticketTypeId) {
    }

    /** The QR payload is included so staff can show or print the pass; the token itself is the secret. */
    public record PassResponse(UUID id, UUID eventId, UUID requestId, String guestName, String guestPhone, String guestEmail,
                               Gender gender, int admits, int admitted, int admittedMale, int admittedFemale, String code,
                               String qrPayload, String token, PassStatus status, Instant checkedInAt, Instant createdAt,
                               UUID ticketTypeId, BigDecimal price) {
        public static PassResponse of(Pass p) {
            return new PassResponse(p.getId(), p.getEventId(), p.getRequestId(), p.getGuestName(), p.getGuestPhone(),
                    p.getGuestEmail(), p.getGender(), p.getAdmits(), p.getAdmitted(), p.getAdmittedMale(), p.getAdmittedFemale(),
                    p.getCode(), p.qrPayload(), p.getToken(), p.getStatus(), p.getCheckedInAt(), p.getCreatedAt(),
                    p.getTicketTypeId(), p.getPrice());
        }
    }

    public record CheckInBody(@NotBlank @Size(max = 100) String scanned) {
    }

    public record CheckInResponse(String guestName, int admits, int admitted, String eventName, String code, Instant checkedInAt) {
    }
}
