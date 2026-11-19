package com.werkhaus.velvet.reservation.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.werkhaus.velvet.common.error.BusinessRuleException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** BR-02 bookkeeping: pending requests hold covers too, and buckets stay separate. */
class SlotCapacityTest {

    final Instant now = Instant.now();

    SlotCapacity slot(int capacity) {
        return new SlotCapacity(UUID.randomUUID(), UUID.randomUUID(), LocalDate.now(), UUID.randomUUID(), capacity);
    }

    @Test
    void pendingRequestsHoldCovers() {
        SlotCapacity s = slot(10);
        s.requireRoomFor(6);
        s.apply(null, 0, ReservationStatus.REQUESTED, 6, now);
        assertThat(s.getPending()).isEqualTo(6);
        assertThatThrownBy(() -> s.requireRoomFor(5))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Only 4 covers left");
    }

    @Test
    void approvalMovesCoversFromPendingToConfirmed() {
        SlotCapacity s = slot(10);
        s.apply(null, 0, ReservationStatus.REQUESTED, 4, now);
        s.apply(ReservationStatus.REQUESTED, 4, ReservationStatus.CONFIRMED, 4, now);
        assertThat(s.getPending()).isZero();
        assertThat(s.getConfirmed()).isEqualTo(4);
        assertThat(s.total()).isEqualTo(4);
    }

    @Test
    void checkInSeatsTheActualAttendanceAndCancellationReleases() {
        SlotCapacity s = slot(10);
        s.apply(null, 0, ReservationStatus.CONFIRMED, 6, now);
        s.apply(ReservationStatus.CONFIRMED, 6, ReservationStatus.ARRIVED, 5, now);
        assertThat(s.getSeated()).isEqualTo(5);
        assertThat(s.getConfirmed()).isZero();
        s.apply(null, 0, ReservationStatus.CONFIRMED, 2, now);
        s.apply(ReservationStatus.CONFIRMED, 2, ReservationStatus.CANCELLED, 0, now);
        assertThat(s.total()).isEqualTo(5);
    }

    @Test
    void fullSlotSaysSo() {
        SlotCapacity s = slot(4);
        s.apply(null, 0, ReservationStatus.CONFIRMED, 4, now);
        assertThatThrownBy(() -> s.requireRoomFor(1)).hasMessageContaining("fully booked")
                .satisfies(e -> assertThat(((BusinessRuleException) e).errorCode().code()).isEqualTo("BR-02"));
    }

    @Test
    void countersNeverGoNegative() {
        SlotCapacity s = slot(4);
        assertThatThrownBy(() -> s.apply(ReservationStatus.CONFIRMED, 2, ReservationStatus.CANCELLED, 0, now))
                .isInstanceOf(IllegalStateException.class);
    }
}
