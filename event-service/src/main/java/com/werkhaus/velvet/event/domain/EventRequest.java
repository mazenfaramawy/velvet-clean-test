package com.werkhaus.velvet.event.domain;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.common.persistence.BaseEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * A group asking for places at an event from its public page: the host (who gets the emails)
 * plus everyone coming with them, each named with a gender. Staff approve or reject it; on
 * approval every person gets their own pass.
 */
@Entity
@Table(name = "event_request")
public class EventRequest extends BaseEntity {

    public static final int MAX_PARTY = 20;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "event_id", nullable = false, updatable = false)
    private UUID eventId;

    @Column(nullable = false, length = 8, updatable = false)
    private String code;

    @Column(name = "host_guest_id")
    private UUID hostGuestId;

    @Column(name = "host_name", nullable = false, length = 120)
    private String hostName;

    @Column(name = "host_phone", nullable = false, length = 16)
    private String hostPhone;

    @Column(name = "host_email", nullable = false, length = 254)
    private String hostEmail;

    @Enumerated(EnumType.STRING)
    @Column(name = "host_gender", nullable = false, length = 8)
    private Gender hostGender;

    @Column(name = "party_size", nullable = false)
    private int partySize;

    @Column(length = 500)
    private String note;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private EventRequestStatus status = EventRequestStatus.PENDING;

    @Column(name = "decided_by")
    private UUID decidedBy;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "decision_reason", length = 300)
    private String decisionReason;

    @Column(name = "host_ticket_type_id")
    private UUID hostTicketTypeId;

    @Column(name = "passcode_id")
    private UUID passcodeId;

    @Column(name = "amount_due", nullable = false, precision = 10, scale = 2)
    private BigDecimal amountDue = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", nullable = false, length = 8)
    private PaymentStatus paymentStatus = PaymentStatus.NONE;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Column(name = "paid_by")
    private UUID paidBy;

    @Column(name = "age_confirmed", nullable = false)
    private boolean ageConfirmed;

    @Version
    private int version;

    @OneToMany(mappedBy = "request", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position")
    private List<EventRequestGuest> guests = new ArrayList<>();

    protected EventRequest() {
    }

    public EventRequest(Event event, UUID hostGuestId, String hostName, String hostPhone, String hostEmail,
                        Gender hostGender, String note) {
        this.organizationId = event.getOrganizationId();
        this.eventId = event.getId();
        this.code = Pass.newCode();
        this.hostGuestId = hostGuestId;
        this.hostName = hostName;
        this.hostPhone = hostPhone;
        this.hostEmail = hostEmail;
        this.hostGender = hostGender;
        this.note = note == null || note.isBlank() ? null : note.trim();
        this.partySize = 1;
    }

    /** Everyone after the host, in the order the guest typed them. */
    public void addGuest(String fullName, String phone, String email, Gender gender) {
        addGuest(fullName, phone, email, gender, null);
    }

    public void addGuest(String fullName, String phone, String email, Gender gender, UUID ticketTypeId) {
        if (partySize >= MAX_PARTY) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, null, java.util.Map.of("guests", "at most " + (MAX_PARTY - 1)));
        }
        guests.add(new EventRequestGuest(this, guests.size() + 1, fullName, blankToNull(phone), blankToNull(email), gender, ticketTypeId));
        partySize = guests.size() + 1;
    }

    /** Tickets, passcode and what the group owes; free groups have nothing to pay. */
    public void price(UUID hostTicketTypeId, UUID passcodeId, BigDecimal amountDue, boolean ageConfirmed) {
        this.hostTicketTypeId = hostTicketTypeId;
        this.passcodeId = passcodeId;
        this.amountDue = amountDue.setScale(2, java.math.RoundingMode.HALF_UP);
        this.paymentStatus = amountDue.signum() > 0 ? PaymentStatus.UNPAID : PaymentStatus.NONE;
        this.ageConfirmed = ageConfirmed;
    }

    /** Staff took the money (at the door, or by transfer) until online payment exists. */
    public void markPaid(UUID by, Instant at) {
        if (paymentStatus == PaymentStatus.NONE) {
            throw new ApiException(ErrorCode.CONFLICT, "This request has nothing to pay");
        }
        if (status == EventRequestStatus.REJECTED || status == EventRequestStatus.CANCELLED) {
            throw new ApiException(ErrorCode.CONFLICT, "This request was " + status.name().toLowerCase());
        }
        if (paymentStatus == PaymentStatus.PAID) {
            throw new ApiException(ErrorCode.CONFLICT, "Already marked as paid");
        }
        paymentStatus = PaymentStatus.PAID;
        paidAt = at;
        paidBy = by;
    }

    /** Undo a mistaken "paid". */
    public void markUnpaid() {
        if (paymentStatus == PaymentStatus.PAID) {
            paymentStatus = PaymentStatus.UNPAID;
            paidAt = null;
            paidBy = null;
        }
    }

    public void regenerateCode() {
        this.code = Pass.newCode();
    }

    public void approve(UUID by, Instant at) {
        requirePending();
        status = EventRequestStatus.APPROVED;
        decidedBy = by;
        decidedAt = at;
    }

    public void reject(UUID by, Instant at, String reason) {
        requirePending();
        status = EventRequestStatus.REJECTED;
        decidedBy = by;
        decidedAt = at;
        decisionReason = reason == null || reason.isBlank() ? null : reason.trim();
    }

    public void linkHostProfile(UUID guestId, String normalisedPhone) {
        this.hostGuestId = guestId;
        this.hostPhone = normalisedPhone;
    }

    private void requirePending() {
        if (status != EventRequestStatus.PENDING) {
            throw new ApiException(ErrorCode.INVALID_TRANSITION, "This request was already " + status.name().toLowerCase());
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public UUID getEventId() {
        return eventId;
    }

    public String getCode() {
        return code;
    }

    public UUID getHostGuestId() {
        return hostGuestId;
    }

    public String getHostName() {
        return hostName;
    }

    public String getHostPhone() {
        return hostPhone;
    }

    public String getHostEmail() {
        return hostEmail;
    }

    public Gender getHostGender() {
        return hostGender;
    }

    public int getPartySize() {
        return partySize;
    }

    public String getNote() {
        return note;
    }

    public EventRequestStatus getStatus() {
        return status;
    }

    public UUID getDecidedBy() {
        return decidedBy;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public String getDecisionReason() {
        return decisionReason;
    }

    public UUID getHostTicketTypeId() {
        return hostTicketTypeId;
    }

    public UUID getPasscodeId() {
        return passcodeId;
    }

    public BigDecimal getAmountDue() {
        return amountDue;
    }

    public PaymentStatus getPaymentStatus() {
        return paymentStatus;
    }

    public Instant getPaidAt() {
        return paidAt;
    }

    public boolean isAgeConfirmed() {
        return ageConfirmed;
    }

    public List<EventRequestGuest> getGuests() {
        return Collections.unmodifiableList(guests);
    }

    public long men() {
        return (hostGender == Gender.MALE ? 1 : 0) + guests.stream().filter(g -> g.getGender() == Gender.MALE).count();
    }

    public long women() {
        return partySize - men();
    }
}
