package com.werkhaus.velvet.reservation.domain;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.BusinessRuleException;
import com.werkhaus.velvet.common.error.ErrorCode;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * The reservation lifecycle as an explicit state machine. Every change of status goes through
 * {@link #requireTransitionTo}; nothing else in the code compares statuses to decide what is allowed.
 *
 * <pre>
 *   (new) ──public──▶ REQUESTED ──▶ CONFIRMED ──▶ ARRIVED ──▶ COMPLETED
 *   (new) ──direct──▶ CONFIRMED        │   │           ▲
 *   (new) ──walk-in─────────────────────────────────────┘ (ARRIVED)
 *   REQUESTED ──▶ DECLINED | CANCELLED
 *   CONFIRMED ──▶ CANCELLED | NO_SHOW
 * </pre>
 */
public enum ReservationStatus {
    REQUESTED, CONFIRMED, DECLINED, ARRIVED, COMPLETED, CANCELLED, NO_SHOW;

    private static final Map<ReservationStatus, Set<ReservationStatus>> ALLOWED = new EnumMap<>(ReservationStatus.class);

    static {
        ALLOWED.put(REQUESTED, EnumSet.of(CONFIRMED, DECLINED, CANCELLED));
        ALLOWED.put(CONFIRMED, EnumSet.of(ARRIVED, NO_SHOW, CANCELLED));
        ALLOWED.put(ARRIVED, EnumSet.of(COMPLETED));
        ALLOWED.put(DECLINED, EnumSet.noneOf(ReservationStatus.class));
        ALLOWED.put(COMPLETED, EnumSet.noneOf(ReservationStatus.class));
        ALLOWED.put(CANCELLED, EnumSet.noneOf(ReservationStatus.class));
        ALLOWED.put(NO_SHOW, EnumSet.noneOf(ReservationStatus.class));
    }

    /** How a reservation may begin: public request, direct booking (phone/DM), walk-in. */
    public static final Set<ReservationStatus> INITIAL = Collections.unmodifiableSet(EnumSet.of(REQUESTED, CONFIRMED, ARRIVED));

    /** Holds its table for the slot (BR-03) — mirrors the partial unique index. */
    public static final Set<ReservationStatus> HOLDING_TABLE = Collections.unmodifiableSet(EnumSet.of(REQUESTED, CONFIRMED, ARRIVED));

    /** Blocks the same phone from booking the same slot again (BR-13) — mirrors the partial unique index. */
    public static final Set<ReservationStatus> ACTIVE_FOR_PHONE = Collections.unmodifiableSet(EnumSet.of(REQUESTED, CONFIRMED));

    public Set<ReservationStatus> allowedTargets() {
        return Collections.unmodifiableSet(ALLOWED.get(this));
    }

    public boolean canTransitionTo(ReservationStatus target) {
        return ALLOWED.get(this).contains(target);
    }

    public boolean isTerminal() {
        return ALLOWED.get(this).isEmpty();
    }

    /**
     * @throws BusinessRuleException BR-07 (approve/decline a non-request), BR-08 (no-show from a
     *                               non-confirmed reservation)
     * @throws ApiException          409 INVALID_TRANSITION for every other forbidden move
     */
    public void requireTransitionTo(ReservationStatus target) {
        if (canTransitionTo(target)) {
            return;
        }
        if ((target == CONFIRMED || target == DECLINED) && this != REQUESTED) {
            throw new BusinessRuleException(ErrorCode.BR_07,
                    "Only requested reservations can be approved or declined (this one is " + this + ")");
        }
        if (target == NO_SHOW) {
            throw new BusinessRuleException(ErrorCode.BR_08,
                    "Only confirmed reservations can be marked as no-show (this one is " + this + ")");
        }
        throw new ApiException(ErrorCode.INVALID_TRANSITION, "Cannot change a " + this + " reservation to " + target);
    }
}
