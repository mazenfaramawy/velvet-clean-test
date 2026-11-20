package com.werkhaus.velvet.event.domain;

/** Door policy on who a group may be made of, checked when a guest requests. */
public enum GenderRule {
    /** Anyone. */
    NONE,
    /** No all-male groups: a group with men must include at least one woman. */
    MIXED,
    /** At least as many women as men in every group. */
    FEMALE_MAJORITY;

    /** Why a group of this make-up is refused, or null if it's fine. */
    public String refusal(long men, long women) {
        return switch (this) {
            case NONE -> null;
            case MIXED -> men > 0 && women == 0 ? "This event is for mixed groups only: add at least one woman to your group" : null;
            case FEMALE_MAJORITY -> women < men ? "This event needs at least as many women as men in each group" : null;
        };
    }
}
