package com.werkhaus.velvet.reservation.api.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.werkhaus.velvet.reservation.domain.MessageTemplate;
import com.werkhaus.velvet.reservation.domain.NotificationLogEntry;
import com.werkhaus.velvet.reservation.domain.Reservation;
import com.werkhaus.velvet.reservation.domain.ReservationAuditEntry;
import com.werkhaus.velvet.reservation.domain.ReservationSource;
import com.werkhaus.velvet.reservation.domain.ReservationStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public final class ReservationDtos {

    private ReservationDtos() {
    }

    // --- requests -------------------------------------------------------------------------------

    public record PublicRequestBody(
            @NotNull LocalDate date,
            @NotNull UUID slotId,
            @NotNull @Min(1) @Max(50) Integer partySize,
            @NotBlank @Size(min = 2, max = 120) String fullName,
            @NotBlank @Size(max = 30) String phone,
            @Email @Size(max = 254) String email,
            @Size(max = 500) String note) {
    }

    public record DirectBookingBody(
            @NotNull LocalDate date,
            @NotNull UUID slotId,
            @NotNull @Min(1) @Max(100) Integer partySize,
            @NotBlank @Size(min = 2, max = 120) String fullName,
            @NotBlank @Size(max = 30) String phone,
            @Email @Size(max = 254) String email,
            UUID tableId,
            @JsonFormat(pattern = "HH:mm") LocalTime arrivalTime,
            @Size(max = 500) String note) {
    }

    public record WalkInBody(
            @NotNull @Min(1) @Max(100) Integer partySize,
            @NotNull @Min(0) Integer attendedMale,
            @NotNull @Min(0) Integer attendedFemale,
            @NotBlank @Size(min = 2, max = 120) String fullName,
            @NotBlank @Size(max = 30) String phone,
            @Email @Size(max = 254) String email,
            UUID tableId,
            UUID slotId) {
    }

    public record ApproveBody(@NotNull UUID tableId) {
    }

    public record DeclineBody(@NotBlank @Size(max = 300) String reason) {
    }

    public record CheckInBody(@NotNull @Min(0) Integer attendedMale, @NotNull @Min(0) Integer attendedFemale, UUID tableId) {
    }

    public record CancelBody(@NotNull UUID templateId) {
    }

    public record TableBody(@NotNull UUID tableId) {
    }

    public record UpdateBody(@Size(max = 500) String staffNote, @JsonFormat(pattern = "HH:mm") LocalTime arrivalTime) {
    }

    public record PublicCancelBody(@NotBlank @Size(max = 30) String phone) {
    }

    // --- responses ------------------------------------------------------------------------------

    public record TableRef(UUID id, String label) {
    }

    public record GuestRef(UUID id, String fullName, String phone, String email, boolean highCaliber) {
    }

    public record ReservationResponse(
            UUID id, String bookingCode, ReservationStatus status, ReservationSource source,
            UUID venueId, String venueName, UUID slotId, String slotName, LocalDate serviceDate,
            Instant slotStartsAt, Instant slotEndsAt, Instant arrivalAt, int partySize,
            TableRef table, GuestRef guest, Integer attendedMale, Integer attendedFemale,
            String guestNote, String staffNote, String statusReason,
            Instant createdAt, Instant confirmedAt, Instant arrivedAt, Instant completedAt, Instant cancelledAt,
            List<ReservationStatus> allowedNext) {

        public static ReservationResponse of(Reservation r) {
            return new ReservationResponse(r.getId(), r.getBookingCode(), r.getStatus(), r.getSource(),
                    r.getVenueId(), r.getVenueName(), r.getSlotId(), r.getSlotName(), r.getServiceDate(),
                    r.getSlotStartsAt(), r.getSlotEndsAt(), r.getArrivalAt(), r.getPartySize(),
                    r.getTableId() == null ? null : new TableRef(r.getTableId(), r.getTableLabel()),
                    new GuestRef(r.getGuestId(), r.getGuestName(), r.getGuestPhone(), r.getGuestEmail(), r.isHighCaliber()),
                    r.getAttendedMale(), r.getAttendedFemale(), r.getGuestNote(), r.getStaffNote(), r.getStatusReason(),
                    r.getCreatedAt(), r.getConfirmedAt(), r.getArrivedAt(), r.getCompletedAt(), r.getCancelledAt(),
                    r.getStatus().allowedTargets().stream().sorted().toList());
        }
    }

    /** What the guest sees: no internal IDs, no phone, no staff notes. */
    public record PublicReservationResponse(String bookingCode, String status, String venueName, LocalDate date,
                                            String slotName, Instant arrivalAt, int partySize, String guestName,
                                            boolean cancellable) {

        public static PublicReservationResponse of(Reservation r, Instant now) {
            String status = switch (r.getStatus()) {
                case REQUESTED -> "PENDING";
                case CONFIRMED, ARRIVED, COMPLETED -> "CONFIRMED";
                case DECLINED -> "DECLINED";
                case CANCELLED -> "CANCELLED";
                case NO_SHOW -> "MISSED";
            };
            boolean cancellable = r.getStatus().canTransitionTo(ReservationStatus.CANCELLED) && now.isBefore(r.getSlotStartsAt());
            String firstName = r.getGuestName().split("\\s+")[0];
            return new PublicReservationResponse(r.getBookingCode(), status, r.getVenueName(), r.getServiceDate(),
                    r.getSlotName(), r.getArrivalAt(), r.getPartySize(), firstName, cancellable);
        }
    }

    public record NoShowResponse(ReservationResponse reservation, boolean guestAutoBlacklisted) {
    }

    public record AuditEntryResponse(Instant at, String actorType, UUID actorId, ReservationStatus from,
                                     ReservationStatus to, String reason) {
        public static AuditEntryResponse of(ReservationAuditEntry e) {
            return new AuditEntryResponse(e.getAt(), e.getActorType(), e.getActorId(),
                    e.getFromStatus() == null ? null : ReservationStatus.valueOf(e.getFromStatus()),
                    e.getToStatus() == null ? null : ReservationStatus.valueOf(e.getToStatus()), e.getReason());
        }
    }

    public record NotificationResponse(Instant at, String kind, String channel, String recipient, String subject,
                                       String status, String detail) {
        public static NotificationResponse of(NotificationLogEntry n) {
            return new NotificationResponse(n.getAt(), n.getKind(), n.getChannel(), n.getRecipient(), n.getSubject(),
                    n.getStatus(), n.getDetail());
        }
    }

    // --- message templates ------------------------------------------------------------------------

    public record TemplateBody(UUID venueId,
                               @NotBlank @Size(max = 80) String title,
                               @NotBlank @Size(max = 150) String subject,
                               @NotBlank @Size(max = 4000) String body) {
    }

    public record TemplateUpdateBody(@Size(min = 1, max = 80) String title,
                                     @Size(min = 1, max = 150) String subject,
                                     @Size(min = 1, max = 4000) String body,
                                     Boolean active) {
    }

    public record TemplateResponse(UUID id, UUID venueId, String title, String subject, String body, boolean active) {
        public static TemplateResponse of(MessageTemplate t) {
            return new TemplateResponse(t.getId(), t.getVenueId(), t.getTitle(), t.getSubject(), t.getBody(), t.isActive());
        }
    }

    public record PreviewResponse(UUID templateId, String title, String to, String subject, String body) {
    }
}
