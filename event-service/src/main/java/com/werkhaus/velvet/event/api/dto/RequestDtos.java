package com.werkhaus.velvet.event.api.dto;

import com.werkhaus.velvet.event.domain.Event;
import com.werkhaus.velvet.event.domain.EventNotification;
import com.werkhaus.velvet.event.domain.EventRequest;
import com.werkhaus.velvet.event.domain.EventRequestStatus;
import com.werkhaus.velvet.event.domain.Gender;
import com.werkhaus.velvet.event.domain.GenderRule;
import com.werkhaus.velvet.event.domain.PaymentStatus;
import com.werkhaus.velvet.event.domain.TicketType;
import com.werkhaus.velvet.event.domain.Pass;
import com.werkhaus.velvet.event.domain.PassStatus;
import com.werkhaus.velvet.event.service.PassService;
import com.werkhaus.velvet.event.service.RequestService;
import com.werkhaus.velvet.event.service.TicketService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Public event page, guest requests, staff decisions, and the door. */
public final class RequestDtos {

    private RequestDtos() {
    }

    // --- public page ---------------------------------------------------------------------------

    /** A ticket a guest can pick. {@code left} only when the type has its own limit. */
    public record PublicTicketType(UUID id, String name, String description, BigDecimal price, int maxPerRequest,
                                   boolean soldOut, Integer left) {
        public static PublicTicketType of(TicketService.TypeView v) {
            TicketType t = v.type();
            Integer left = t.getCapacity() == null ? null : Math.max(0, t.getCapacity() - v.issued());
            return new PublicTicketType(t.getId(), t.getName(), t.getDescription(), t.getPrice(), t.getMaxPerRequest(),
                    left != null && left == 0, left);
        }
    }

    public record PublicEventResponse(String slug, String name, String description, String houseRules, String venueName,
                                      LocalDate date, Instant startsAt, Instant endsAt, String timezone, int maxGroupSize,
                                      boolean requiresApproval, boolean open, boolean full, String currency, int minAge,
                                      GenderRule genderRule, List<PublicTicketType> ticketTypes) {
        public static PublicEventResponse of(Event e, boolean open, int placesLeft, List<TicketService.TypeView> types) {
            return new PublicEventResponse(e.getSlug(), e.getName(), e.getDescription(), e.getHouseRules(), e.getVenueName(),
                    e.getEventDate(), e.getStartsAt(), e.getEndsAt(), e.getTimezone(), e.getMaxGroupSize(),
                    e.isRequiresApproval(), open, placesLeft == 0, e.getCurrency(), e.getMinAge(), e.getGenderRule(),
                    types.stream().map(PublicTicketType::of).toList());
        }
    }

    /** Someone coming with the host. A phone is optional (it links them to a guest profile). */
    public record PublicPerson(
            @NotBlank @Size(min = 2, max = 120) String fullName,
            @Size(max = 30) String phone,
            @Email @Size(max = 254) String email,
            @NotNull Gender gender,
            UUID ticketTypeId) {
    }

    /**
     * The host (top-level, so the gateway can rate-limit by their phone), everyone with them, and
     * that they accept the house rules.
     */
    public record PublicRequestBody(
            @NotBlank @Size(min = 2, max = 120) String fullName,
            @NotBlank @Size(max = 30) String phone,
            @NotBlank @Email @Size(max = 254) String email,
            @NotNull Gender gender,
            @Valid @Size(max = EventRequest.MAX_PARTY - 1) List<PublicPerson> guests,
            @Size(max = 500) String note,
            @NotNull @AssertTrue(message = "please accept the house rules") Boolean acceptRules,
            UUID ticketTypeId,
            @Size(max = 32) String passcode,
            Boolean ageConfirmed) {
    }

    public record PublicPassLink(String guestName, String code, String token) {
    }

    public record PublicRequestResponse(String code, EventRequestStatus status, String eventName, int partySize,
                                        BigDecimal amountDue, String currency, PaymentStatus paymentStatus,
                                        List<PublicPassLink> passes) {
        public static PublicRequestResponse of(RequestService.RequestView v, Event e) {
            return new PublicRequestResponse(v.request().getCode(), v.request().getStatus(), e.getName(), v.request().getPartySize(),
                    v.request().getAmountDue(), e.getCurrency(), v.request().getPaymentStatus(),
                    v.passes().stream().map(p -> new PublicPassLink(p.getGuestName(), p.getCode(), p.getToken())).toList());
        }
    }

    /** "I have a passcode": the hidden ticket it unlocks. */
    public record UnlockedTicket(PublicTicketType ticketType) {
    }

    /** The guest's own pass page. */
    public record PublicPassResponse(String guestName, String code, String qrPayload, PassStatus status, int admits, int admitted,
                                     String eventName, String venueName, LocalDate date, Instant startsAt, Instant endsAt,
                                     String timezone, boolean eventCancelled, String houseRules) {
        public static PublicPassResponse of(Pass p, Event e) {
            return new PublicPassResponse(p.getGuestName(), p.getCode(), p.qrPayload(), p.getStatus(), p.getAdmits(), p.getAdmitted(),
                    e.getName(), e.getVenueName(), e.getEventDate(), e.getStartsAt(), e.getEndsAt(), e.getTimezone(),
                    !e.isActive(), e.getHouseRules());
        }
    }

    // --- staff ---------------------------------------------------------------------------------

    public record PersonResponse(String fullName, String phone, String email, Gender gender, UUID ticketTypeId, String ticketName) {
    }

    public record EmailResponse(String kind, String recipient, String status, String detail, Instant at) {
        public static EmailResponse of(EventNotification n) {
            return new EmailResponse(n.getKind(), n.getRecipient(), n.getStatus(), n.getDetail(), n.getCreatedAt());
        }
    }

    public record RequestResponse(UUID id, String code, EventRequestStatus status, PersonResponse host, List<PersonResponse> guests,
                                  int partySize, long men, long women, String note, Instant createdAt, Instant decidedAt,
                                  String decisionReason, List<EventDtos.PassResponse> passes, List<EmailResponse> emails,
                                  BigDecimal amountDue, String currency, PaymentStatus paymentStatus, Instant paidAt) {
        public static RequestResponse of(RequestService.RequestView v) {
            EventRequest r = v.request();
            return new RequestResponse(r.getId(), r.getCode(), r.getStatus(),
                    new PersonResponse(r.getHostName(), r.getHostPhone(), r.getHostEmail(), r.getHostGender(),
                            r.getHostTicketTypeId(), v.ticketNames().get(r.getHostTicketTypeId())),
                    r.getGuests().stream().map(g -> new PersonResponse(g.getFullName(), g.getPhone(), g.getEmail(), g.getGender(),
                            g.getTicketTypeId(), v.ticketNames().get(g.getTicketTypeId()))).toList(),
                    r.getPartySize(), r.men(), r.women(), r.getNote(), r.getCreatedAt(), r.getDecidedAt(), r.getDecisionReason(),
                    v.passes().stream().map(EventDtos.PassResponse::of).toList(),
                    v.emails().stream().map(EmailResponse::of).toList(),
                    r.getAmountDue(), v.currency(), r.getPaymentStatus(), r.getPaidAt());
        }
    }

    public record PaymentBody(@NotNull Boolean paid) {
    }

    public record RejectBody(@Size(max = 300) String reason) {
    }

    // --- door ----------------------------------------------------------------------------------

    public record AdmitBody(@NotNull @Min(0) @Max(20) Integer men, @NotNull @Min(0) @Max(20) Integer women) {
    }

    /** At the door. For a pass from a request, the group's payment too, so an unpaid group pays first. */
    public record DoorPassResponse(UUID passId, String guestName, Gender gender, String code, int admits, int admitted,
                                   int remaining, int admittedMale, int admittedFemale, Instant checkedInAt,
                                   UUID eventId, String eventName, LocalDate eventDate, PassService.DoorState state,
                                   String message, String ticketName, BigDecimal price, UUID requestId, String hostName,
                                   Integer groupSize, BigDecimal amountDue, String currency, PaymentStatus paymentStatus,
                                   List<String> tables) {
        public static DoorPassResponse of(PassService.DoorCheck c) {
            Pass p = c.pass();
            EventRequest r = c.request();
            return new DoorPassResponse(p.getId(), p.getGuestName(), p.getGender(), p.getCode(), p.getAdmits(), p.getAdmitted(),
                    p.remaining(), p.getAdmittedMale(), p.getAdmittedFemale(), p.getCheckedInAt(), c.event().getId(),
                    c.event().getName(), c.event().getEventDate(), c.state(), c.message(), c.ticketName(), p.getPrice(),
                    r == null ? null : r.getId(), r == null ? null : r.getHostName(), r == null ? null : r.getPartySize(),
                    r == null ? null : r.getAmountDue(), c.event().getCurrency(), r == null ? null : r.getPaymentStatus(),
                    c.tables());
        }
    }
}
