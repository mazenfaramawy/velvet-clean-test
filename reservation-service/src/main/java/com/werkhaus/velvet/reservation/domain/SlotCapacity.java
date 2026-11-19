package com.werkhaus.velvet.reservation.domain;

import com.werkhaus.velvet.common.error.BusinessRuleException;
import com.werkhaus.velvet.common.error.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Covers held in one slot on one date (BR-02). Always loaded with a row lock, so concurrent
 * bookings for the same slot are serialized and can never together exceed capacity.
 * Pending requests hold covers too; the three counters are kept separate for the dashboard.
 */
@Entity
@Table(name = "slot_capacity")
@IdClass(SlotCapacity.Key.class)
public class SlotCapacity {

    @Id
    @Column(name = "venue_id")
    private UUID venueId;

    @Id
    @Column(name = "slot_id")
    private UUID slotId;

    @Id
    @Column(name = "service_date")
    private LocalDate serviceDate;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(nullable = false)
    private int capacity;

    @Column(name = "covers_pending", nullable = false)
    private int pending;

    @Column(name = "covers_confirmed", nullable = false)
    private int confirmed;

    @Column(name = "covers_seated", nullable = false)
    private int seated;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected SlotCapacity() {
    }

    /** For tests and the demo seed; production rows are created by the repository's insert-if-absent. */
    public SlotCapacity(UUID venueId, UUID slotId, LocalDate serviceDate, UUID organizationId, int capacity) {
        this.venueId = venueId;
        this.slotId = slotId;
        this.serviceDate = serviceDate;
        this.organizationId = organizationId;
        this.capacity = capacity;
        this.updatedAt = Instant.now();
    }

    public int total() {
        return pending + confirmed + seated;
    }

    public int remaining() {
        return Math.max(0, capacity - total());
    }

    /** The admin may have changed capacity since the row was created: always use the current value. */
    public void refreshCapacity(int current) {
        this.capacity = current;
    }

    /** BR-02: adding {@code covers} must not take the slot past capacity. */
    public void requireRoomFor(int covers) {
        if (total() + covers > capacity) {
            throw new BusinessRuleException(ErrorCode.BR_02,
                    remaining() == 0 ? "This time is fully booked"
                            : "Only " + remaining() + " covers left in this slot",
                    Map.of("remaining", remaining(), "partySize", covers));
        }
    }

    /** Move covers between buckets when a reservation changes status (negative = release). */
    public void apply(ReservationStatus from, int fromCovers, ReservationStatus to, int toCovers, Instant now) {
        add(from, -fromCovers);
        add(to, toCovers);
        updatedAt = now;
    }

    private void add(ReservationStatus status, int covers) {
        if (status == null || covers == 0) {
            return;
        }
        switch (status) {
            case REQUESTED -> pending += covers;
            case CONFIRMED -> confirmed += covers;
            case ARRIVED, COMPLETED -> seated += covers;
            default -> {
            }
        }
        if (pending < 0 || confirmed < 0 || seated < 0) {
            throw new IllegalStateException("Capacity counters went negative for slot " + slotId + " on " + serviceDate);
        }
    }

    public UUID getVenueId() {
        return venueId;
    }

    public UUID getSlotId() {
        return slotId;
    }

    public LocalDate getServiceDate() {
        return serviceDate;
    }

    public int getCapacity() {
        return capacity;
    }

    public int getPending() {
        return pending;
    }

    public int getConfirmed() {
        return confirmed;
    }

    public int getSeated() {
        return seated;
    }

    public static class Key implements Serializable {
        private UUID venueId;
        private UUID slotId;
        private LocalDate serviceDate;

        public Key() {
        }

        public Key(UUID venueId, UUID slotId, LocalDate serviceDate) {
            this.venueId = venueId;
            this.slotId = slotId;
            this.serviceDate = serviceDate;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Key k && venueId.equals(k.venueId) && slotId.equals(k.slotId) && serviceDate.equals(k.serviceDate);
        }

        @Override
        public int hashCode() {
            return Objects.hash(venueId, slotId, serviceDate);
        }
    }
}
