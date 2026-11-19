package com.werkhaus.velvet.event.api.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.werkhaus.velvet.event.domain.Event;
import com.werkhaus.velvet.event.domain.EventStatus;
import com.werkhaus.velvet.event.domain.Pass;
import com.werkhaus.velvet.event.domain.PassStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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

    public record UpdateEventBody(@Size(min = 2, max = 120) String name, @Size(max = 1000) String description,
                                  @Min(1) @Max(20000) Integer capacity) {
    }

    public record EventResponse(UUID id, UUID venueId, String venueName, String name, String description,
                                LocalDate date, Instant startsAt, Instant endsAt, String timezone, int capacity,
                                int admitsIssued, EventStatus status) {
        public static EventResponse of(Event e, int issued) {
            return new EventResponse(e.getId(), e.getVenueId(), e.getVenueName(), e.getName(), e.getDescription(),
                    e.getEventDate(), e.getStartsAt(), e.getEndsAt(), e.getTimezone(), e.getCapacity(), issued, e.getStatus());
        }
    }

    public record IssuePassBody(
            @NotBlank @Size(min = 2, max = 120) String fullName,
            @NotBlank @Size(max = 30) String phone,
            @Email @Size(max = 254) String email,
            @Min(1) @Max(20) Integer admits) {
    }

    /** The QR payload is included so staff can show or print the pass; the token itself is the secret. */
    public record PassResponse(UUID id, UUID eventId, String guestName, String guestPhone, String guestEmail, int admits,
                               String code, String qrPayload, PassStatus status, Instant checkedInAt, Instant createdAt) {
        public static PassResponse of(Pass p) {
            return new PassResponse(p.getId(), p.getEventId(), p.getGuestName(), p.getGuestPhone(), p.getGuestEmail(),
                    p.getAdmits(), p.getCode(), p.qrPayload(), p.getStatus(), p.getCheckedInAt(), p.getCreatedAt());
        }
    }

    public record CheckInBody(@NotBlank @Size(max = 100) String scanned) {
    }

    public record CheckInResponse(String guestName, int admits, String eventName, String code, Instant checkedInAt) {
    }
}
