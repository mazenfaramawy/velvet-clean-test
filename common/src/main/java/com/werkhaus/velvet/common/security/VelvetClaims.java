package com.werkhaus.velvet.common.security;

/** Names of the custom claims identity-service puts in every access token. */
public final class VelvetClaims {

    public static final String ISSUER = "velvet-identity";

    /** Organization UUID. Absent for SUPER_ADMIN. */
    public static final String ORGANIZATION_ID = "org";
    /** One of {@link Role}. */
    public static final String ROLE = "role";
    /** Venue UUIDs an AGENT may work at. Absent for ADMIN/SUPER_ADMIN (they see the whole org). */
    public static final String VENUE_IDS = "venues";
    public static final String NAME = "name";
    public static final String EMAIL = "email";

    private VelvetClaims() {
    }
}
