package com.werkhaus.velvet.common.security;

/** Staff roles. Guests never have accounts; public endpoints run unauthenticated. */
public enum Role {
    /** Werkhaus operator: creates organizations and may act inside any of them (always audited). */
    SUPER_ADMIN,
    /** Runs one organization: venues, setup, staff approval, blacklist. */
    ADMIN,
    /** Runs service at the venues assigned to them. */
    AGENT;

    public String authority() {
        return "ROLE_" + name();
    }
}
