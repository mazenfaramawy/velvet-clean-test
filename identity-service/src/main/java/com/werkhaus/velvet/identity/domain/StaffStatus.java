package com.werkhaus.velvet.identity.domain;

/** PENDING → ACTIVE (approval) → DEACTIVATED (and back to ACTIVE on reactivation). */
public enum StaffStatus {
    /** Signed up with an invite code, waiting for an ADMIN. Cannot sign in (BR-14). */
    PENDING,
    ACTIVE,
    /** Removed from service: cannot sign in, sessions revoked. History is kept. */
    DEACTIVATED
}
