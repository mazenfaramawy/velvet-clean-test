package com.werkhaus.velvet.reservation.domain;

import com.werkhaus.velvet.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * A booking of one party into one slot of one venue on one service date.
 * Guest and table live in other services: their IDs are stored with a snapshot of what staff need
 * on screen (name, phone, table label) so lists never call other services.
 * Status changes only via {@link #moveTo}, which enforces {@link ReservationStatus}.
 */
@Entity
@Table(name = "reservation")
public class Reservation extends BaseEntity {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "venue_id", nullable = false, updatable = false)
    private UUID venueId;

    @Column(name = "venue_name", nullable = false, length = 120)
    private String venueName;

    @Column(name = "slot_id", nullable = false, updatable = false)
    private UUID slotId;

    @Column(name = "slot_name", nullable = false, length = 60)
    private String slotName;

    @Column(name = "service_date", nullable = false, updatable = false)
    private LocalDate serviceDate;

    @Column(name = "slot_starts_at", nullable = false)
    private Instant slotStartsAt;

    @Column(name = "slot_ends_at", nullable = false)
    private Instant slotEndsAt;

    @Column(name = "arrival_at", nullable = false)
    private Instant arrivalAt;

    @Column(name = "table_id")
    private UUID tableId;

    @Column(name = "table_label", length = 20)
    private String tableLabel;

    @Column(name = "guest_id", nullable = false, updatable = false)
    private UUID guestId;

    @Column(name = "guest_name", nullable = false, length = 120)
    private String guestName;

    @Column(name = "guest_phone", nullable = false, length = 16)
    private String guestPhone;

    @Column(name = "guest_email", length = 254)
    private String guestEmail;

    @Column(name = "high_caliber", nullable = false)
    private boolean highCaliber;

    @Column(name = "party_size", nullable = false)
    private int partySize;

    @Column(name = "attended_male")
    private Integer attendedMale;

    @Column(name = "attended_female")
    private Integer attendedFemale;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16, updatable = false)
    private ReservationSource source;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ReservationStatus status;

    @Column(name = "booking_code", nullable = false, length = 8, updatable = false)
    private String bookingCode;

    @Column(name = "guest_note", length = 500)
    private String guestNote;

    @Column(name = "staff_note", length = 500)
    private String staffNote;

    @Column(name = "status_reason", length = 500)
    private String statusReason;

    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "arrived_at")
    private Instant arrivedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "reminder_sent_at")
    private Instant reminderSentAt;

    @Version
    private int version;

    protected Reservation() {
    }

    /** Everything known when a booking is made; the status machine starts from {@code initial}. */
    public record Draft(UUID id, UUID organizationId, UUID venueId, String venueName, UUID slotId, String slotName,
                        LocalDate serviceDate, Instant slotStartsAt, Instant slotEndsAt, Instant arrivalAt,
                        UUID guestId, String guestName, String guestPhone, String guestEmail, boolean highCaliber,
                        int partySize, ReservationSource source, String bookingCode, String guestNote, UUID createdBy) {
    }

    public static Reservation open(Draft d, ReservationStatus initial, Instant now) {
        if (!ReservationStatus.INITIAL.contains(initial)) {
            throw new IllegalArgumentException(initial + " is not an initial status");
        }
        Reservation r = new Reservation();
        r.assignId(d.id());
        r.organizationId = d.organizationId();
        r.venueId = d.venueId();
        r.venueName = d.venueName();
        r.slotId = d.slotId();
        r.slotName = d.slotName();
        r.serviceDate = d.serviceDate();
        r.slotStartsAt = d.slotStartsAt();
        r.slotEndsAt = d.slotEndsAt();
        r.arrivalAt = d.arrivalAt();
        r.guestId = d.guestId();
        r.guestName = d.guestName();
        r.guestPhone = d.guestPhone();
        r.guestEmail = d.guestEmail();
        r.highCaliber = d.highCaliber();
        r.partySize = d.partySize();
        r.source = d.source();
        r.bookingCode = d.bookingCode();
        r.guestNote = d.guestNote();
        r.createdBy = d.createdBy();
        r.status = initial;
        if (initial == ReservationStatus.CONFIRMED) {
            r.confirmedAt = now;
        }
        if (initial == ReservationStatus.ARRIVED) {
            r.arrivedAt = now;
        }
        return r;
    }

    /** The only way the status changes. Returns the previous status (for audit). */
    public ReservationStatus moveTo(ReservationStatus target, String reason, Instant now) {
        ReservationStatus from = status;
        from.requireTransitionTo(target);
        status = target;
        statusReason = reason;
        switch (target) {
            case CONFIRMED -> confirmedAt = now;
            case ARRIVED -> arrivedAt = now;
            case COMPLETED -> completedAt = now;
            case CANCELLED -> cancelledAt = now;
            default -> {
            }
        }
        return from;
    }

    public void assignTable(UUID tableId, String tableLabel) {
        this.tableId = tableId;
        this.tableLabel = tableLabel;
    }

    /** BR-10 is validated before this; the database CHECK guarantees it as well. */
    public void recordAttendance(int male, int female) {
        this.attendedMale = male;
        this.attendedFemale = female;
    }

    public void updateStaffNote(String note) {
        this.staffNote = note;
    }

    public void moveArrival(Instant arrivalAt) {
        this.arrivalAt = arrivalAt;
    }

    public int attended() {
        return (attendedMale == null ? 0 : attendedMale) + (attendedFemale == null ? 0 : attendedFemale);
    }

    /** Covers this reservation currently holds in the slot's capacity (BR-02). */
    public int coversHeld() {
        return switch (status) {
            case REQUESTED, CONFIRMED -> partySize;
            case ARRIVED, COMPLETED -> attended() > 0 ? attended() : partySize;
            default -> 0;
        };
    }

    // --- read ---------------------------------------------------------------------------------

    public UUID getOrganizationId() {
        return organizationId;
    }

    public UUID getVenueId() {
        return venueId;
    }

    public String getVenueName() {
        return venueName;
    }

    public UUID getSlotId() {
        return slotId;
    }

    public String getSlotName() {
        return slotName;
    }

    public LocalDate getServiceDate() {
        return serviceDate;
    }

    public Instant getSlotStartsAt() {
        return slotStartsAt;
    }

    public Instant getSlotEndsAt() {
        return slotEndsAt;
    }

    public Instant getArrivalAt() {
        return arrivalAt;
    }

    public UUID getTableId() {
        return tableId;
    }

    public String getTableLabel() {
        return tableLabel;
    }

    public UUID getGuestId() {
        return guestId;
    }

    public String getGuestName() {
        return guestName;
    }

    public String getGuestPhone() {
        return guestPhone;
    }

    public String getGuestEmail() {
        return guestEmail;
    }

    public boolean isHighCaliber() {
        return highCaliber;
    }

    public int getPartySize() {
        return partySize;
    }

    public Integer getAttendedMale() {
        return attendedMale;
    }

    public Integer getAttendedFemale() {
        return attendedFemale;
    }

    public ReservationSource getSource() {
        return source;
    }

    public ReservationStatus getStatus() {
        return status;
    }

    public String getBookingCode() {
        return bookingCode;
    }

    public String getGuestNote() {
        return guestNote;
    }

    public String getStaffNote() {
        return staffNote;
    }

    public String getStatusReason() {
        return statusReason;
    }

    public UUID getCreatedBy() {
        return createdBy;
    }

    public Instant getConfirmedAt() {
        return confirmedAt;
    }

    public Instant getArrivedAt() {
        return arrivedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public Instant getReminderSentAt() {
        return reminderSentAt;
    }
}
