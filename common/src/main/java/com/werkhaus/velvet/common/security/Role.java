package com.werkhaus.velvet.common.security;

/** Staff roles. Guests never have accounts; public endpoints run unauthenticated. */
public enum Role {
    /** Werkhaus operator: creates organizations and may act inside any of them (always audited). */
    SUPER_ADMIN,
    /** Runs one organization: venues, setup, staff approval, blacklist. */
    ADMIN,
    /** Runs service at the venues assigned to them. */
    AGENT,
    /**
     * A Velvet service acting for one organization when no staff member is involved (e.g. a guest's
     * public booking). Short-lived, only accepted on /internal/** endpoints.
     */
    SERVICE;

    public String authority() {
        return "ROLE_" + name();
    }
}
