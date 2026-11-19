package com.werkhaus.velvet.reservation.domain;

import static com.werkhaus.velvet.reservation.domain.ReservationStatus.ARRIVED;
import static com.werkhaus.velvet.reservation.domain.ReservationStatus.CANCELLED;
import static com.werkhaus.velvet.reservation.domain.ReservationStatus.COMPLETED;
import static com.werkhaus.velvet.reservation.domain.ReservationStatus.CONFIRMED;
import static com.werkhaus.velvet.reservation.domain.ReservationStatus.DECLINED;
import static com.werkhaus.velvet.reservation.domain.ReservationStatus.NO_SHOW;
import static com.werkhaus.velvet.reservation.domain.ReservationStatus.REQUESTED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.werkhaus.velvet.common.error.ApiException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** All 7 × 7 status pairs against the spec's transition table. */
class ReservationStatusTest {

    /** The spec, written out independently of the implementation. */
    static final Map<ReservationStatus, Set<ReservationStatus>> SPEC = Map.of(
            REQUESTED, EnumSet.of(CONFIRMED, DECLINED, CANCELLED),
            CONFIRMED, EnumSet.of(ARRIVED, NO_SHOW, CANCELLED),
            ARRIVED, EnumSet.of(COMPLETED),
            DECLINED, EnumSet.noneOf(ReservationStatus.class),
            COMPLETED, EnumSet.noneOf(ReservationStatus.class),
            CANCELLED, EnumSet.noneOf(ReservationStatus.class),
            NO_SHOW, EnumSet.noneOf(ReservationStatus.class));

    static Stream<Arguments> allPairs() {
        List<Arguments> pairs = new ArrayList<>();
        for (ReservationStatus from : ReservationStatus.values()) {
            for (ReservationStatus to : ReservationStatus.values()) {
                pairs.add(Arguments.of(from, to, SPEC.get(from).contains(to)));
            }
        }
        return pairs.stream();
    }

    @ParameterizedTest(name = "{0} → {1} allowed={2}")
    @MethodSource("allPairs")
    void everyPairMatchesTheSpec(ReservationStatus from, ReservationStatus to, boolean allowed) {
        assertThat(from.canTransitionTo(to)).isEqualTo(allowed);
        if (allowed) {
            assertThatCode(() -> from.requireTransitionTo(to)).doesNotThrowAnyException();
        } else {
            assertThatThrownBy(() -> from.requireTransitionTo(to))
                    .isInstanceOf(ApiException.class)
                    .satisfies(e -> assertThat(((ApiException) e).errorCode().status().value()).isEqualTo(409));
        }
    }

    @Test
    void approvingOrDecliningANonRequestIsBr07() {
        for (ReservationStatus from : EnumSet.complementOf(EnumSet.of(REQUESTED))) {
            assertThatThrownBy(() -> from.requireTransitionTo(CONFIRMED))
                    .satisfies(e -> assertThat(((ApiException) e).errorCode().code()).isEqualTo("BR-07"));
            assertThatThrownBy(() -> from.requireTransitionTo(DECLINED))
                    .satisfies(e -> assertThat(((ApiException) e).errorCode().code()).isEqualTo("BR-07"));
        }
    }

    @Test
    void noShowFromAnythingButConfirmedIsBr08() {
        for (ReservationStatus from : EnumSet.complementOf(EnumSet.of(CONFIRMED))) {
            assertThatThrownBy(() -> from.requireTransitionTo(NO_SHOW))
                    .satisfies(e -> assertThat(((ApiException) e).errorCode().code()).isEqualTo("BR-08"));
        }
    }

    @Test
    void otherForbiddenMovesAreInvalidTransition() {
        assertThatThrownBy(() -> COMPLETED.requireTransitionTo(ARRIVED))
                .satisfies(e -> assertThat(((ApiException) e).errorCode().code()).isEqualTo("INVALID_TRANSITION"));
        assertThatThrownBy(() -> ARRIVED.requireTransitionTo(CANCELLED))
                .satisfies(e -> assertThat(((ApiException) e).errorCode().code()).isEqualTo("INVALID_TRANSITION"));
    }

    @Test
    void reservationsStartOnlyAsRequestedConfirmedOrArrived() {
        assertThat(ReservationStatus.INITIAL).containsExactlyInAnyOrder(REQUESTED, CONFIRMED, ARRIVED);
    }

    @Test
    void terminalStatusesAreFinal() {
        assertThat(EnumSet.allOf(ReservationStatus.class).stream().filter(ReservationStatus::isTerminal))
                .containsExactlyInAnyOrder(DECLINED, COMPLETED, CANCELLED, NO_SHOW);
    }
}
