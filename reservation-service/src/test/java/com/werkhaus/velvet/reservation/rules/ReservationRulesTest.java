package com.werkhaus.velvet.reservation.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.reservation.client.VenueClient.Slot;
import com.werkhaus.velvet.reservation.client.VenueClient.Snapshot;
import com.werkhaus.velvet.reservation.client.VenueClient.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** One nested class per business rule; each failure carries its BR code. */
class ReservationRulesTest {

    static void assertRule(ThrowingCallable call, String code) {
        assertThatThrownBy(call).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode().code()).isEqualTo(code));
    }

    static final LocalDate TODAY = LocalDate.of(2026, 11, 18);
    static final Slot DINNER = new Slot(UUID.randomUUID(), "Slot 1", LocalTime.of(19, 0), LocalTime.of(22, 0),
            Instant.parse("2026-11-18T17:00:00Z"), Instant.parse("2026-11-18T20:00:00Z"), 80);
    static final Slot LATE = new Slot(UUID.randomUUID(), "Slot 2", LocalTime.of(22, 0), LocalTime.of(0, 0),
            Instant.parse("2026-11-18T20:00:00Z"), Instant.parse("2026-11-18T22:00:00Z"), 80);
    static final Table FOUR_TOP = new Table(UUID.randomUUID(), UUID.randomUUID(), "Indoor", "T4", 2, 4);

    static Snapshot snapshot(boolean closed) {
        return new Snapshot(UUID.randomUUID(), UUID.randomUUID(), "Lune", "Africa/Cairo", 80, 30, 15, true,
                TODAY, TODAY, closed, closed ? "Private event" : null, closed ? List.of() : List.of(DINNER, LATE),
                List.of(FOUR_TOP));
    }

    @Nested
    class Br01SlotMustRunOnTheDate {
        @Test
        void offeredSlotIsAccepted() {
            assertThat(ReservationRules.requireSlot(snapshot(false), DINNER.id())).isEqualTo(DINNER);
        }

        @Test
        void unknownSlotIsRejected() {
            assertRule(() -> ReservationRules.requireSlot(snapshot(false), UUID.randomUUID()), "BR-01");
        }

        @Test
        void blackedOutDateIsRejected() {
            assertRule(() -> ReservationRules.requireSlot(snapshot(true), DINNER.id()), "BR-01");
        }

        @Test
        void guestsCannotRequestAStartedSlot() {
            assertThatCode(() -> ReservationRules.requireNotStarted(DINNER, Instant.parse("2026-11-18T16:59:59Z")))
                    .doesNotThrowAnyException();
            assertRule(() -> ReservationRules.requireNotStarted(DINNER, Instant.parse("2026-11-18T17:00:00Z")), "BR-01");
        }

        @Test
        void staffCanBookUntilTheSlotEnds_includingAcrossMidnight() {
            assertThatCode(() -> ReservationRules.requireNotEnded(LATE, Instant.parse("2026-11-18T21:59:00Z")))
                    .doesNotThrowAnyException();
            assertRule(() -> ReservationRules.requireNotEnded(LATE, Instant.parse("2026-11-18T22:00:00Z")), "BR-01");
        }

        @Test
        void arrivalMustBeInsideTheSlot() {
            assertThatCode(() -> ReservationRules.requireArrivalInSlot(Instant.parse("2026-11-18T18:30:00Z"), DINNER))
                    .doesNotThrowAnyException();
            assertRule(() -> ReservationRules.requireArrivalInSlot(Instant.parse("2026-11-18T20:00:00Z"), DINNER), "BR-01");
        }
    }

    @Nested
    class Br04PartyMustFitTheTable {
        @Test
        void withinMinAndMax() {
            assertThatCode(() -> ReservationRules.requireFits(FOUR_TOP, 2)).doesNotThrowAnyException();
            assertThatCode(() -> ReservationRules.requireFits(FOUR_TOP, 4)).doesNotThrowAnyException();
        }

        @Test
        void tooSmallOrTooBig() {
            assertRule(() -> ReservationRules.requireFits(FOUR_TOP, 1), "BR-04");
            assertRule(() -> ReservationRules.requireFits(FOUR_TOP, 5), "BR-04");
        }
    }

    @Nested
    class Br05BookingWindow {
        @Test
        void todayAndTheLastDayAreBookable() {
            assertThatCode(() -> ReservationRules.requireBookableDate(TODAY, TODAY, 30)).doesNotThrowAnyException();
            assertThatCode(() -> ReservationRules.requireBookableDate(TODAY.plusDays(30), TODAY, 30)).doesNotThrowAnyException();
        }

        @Test
        void pastAndBeyondTheWindowAreNot() {
            assertRule(() -> ReservationRules.requireBookableDate(TODAY.minusDays(1), TODAY, 30), "BR-05");
            assertRule(() -> ReservationRules.requireBookableDate(TODAY.plusDays(31), TODAY, 30), "BR-05");
        }

        @Test
        void windowIsConfigurablePerVenue() {
            assertRule(() -> ReservationRules.requireBookableDate(TODAY.plusDays(8), TODAY, 7), "BR-05");
        }
    }

    @Nested
    class Br08NoShowTiming {
        final Instant arrival = Instant.parse("2026-11-18T17:00:00Z");

        @Test
        void notBeforeTheGracePeriod() {
            assertRule(() -> ReservationRules.requireNoShowDue(arrival, 15, arrival.plusSeconds(14 * 60 + 59)), "BR-08");
        }

        @Test
        void fromTheGracePeriodOn() {
            assertThatCode(() -> ReservationRules.requireNoShowDue(arrival, 15, arrival.plusSeconds(15 * 60)))
                    .doesNotThrowAnyException();
        }
    }

    @Nested
    class Br10Attendance {
        @Test
        void maleAndFemaleAddUp() {
            assertThat(ReservationRules.requireAttendance(2, 3)).isEqualTo(5);
            assertThat(ReservationRules.requireAttendance(0, 4)).isEqualTo(4);
        }

        @Test
        void moreThanBookedIsTheHostsCall() {
            assertThat(ReservationRules.requireAttendance(3, 3)).as("6 arrive for a booking of 4").isEqualTo(6);
            assertThat(ReservationRules.arrivalNote(6, 4)).isEqualTo("arrived 6, booked for 4 (+2)");
            assertThat(ReservationRules.arrivalNote(3, 4)).isEqualTo("arrived 3, booked for 4 (-1)");
            assertThat(ReservationRules.arrivalNote(4, 4)).isEqualTo("arrived");
        }

        @Test
        void nobodyNegativeOrImplausibleIsRejected() {
            assertRule(() -> ReservationRules.requireAttendance(0, 0), "BR-10");
            assertRule(() -> ReservationRules.requireAttendance(-1, 3), "BR-10");
            assertRule(() -> ReservationRules.requireAttendance(150, 51), "BR-10");
        }
    }

    @Nested
    class Cancellation {
        final Instant start = Instant.parse("2026-11-18T17:00:00Z");

        @Test
        void guestsAndAgentsOnlyBeforeTheSlotStarts() {
            assertThatCode(() -> ReservationRules.requireCancellableBeforeStart(start, start.minusSeconds(1), false))
                    .doesNotThrowAnyException();
            assertThatThrownBy(() -> ReservationRules.requireCancellableBeforeStart(start, start, false))
                    .isInstanceOf(ApiException.class);
        }

        @Test
        void adminsAtAnyTime() {
            assertThatCode(() -> ReservationRules.requireCancellableBeforeStart(start, start.plusSeconds(3600), true))
                    .doesNotThrowAnyException();
        }
    }
}
