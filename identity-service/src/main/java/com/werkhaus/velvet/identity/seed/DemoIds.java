package com.werkhaus.velvet.identity.seed;

import java.util.UUID;

/**
 * Fixed IDs for demo data, shared by every service's seed so references line up across schemas
 * (there are no cross-schema foreign keys). Documented in docs/seed-data.md.
 */
public final class DemoIds {

    public static final UUID ORGANIZATION = UUID.fromString("00000000-0000-4000-a000-000000000001");
    public static final UUID VENUE_LUNE = UUID.fromString("00000000-0000-4000-a000-000000000101");
    public static final UUID VENUE_CEDAR = UUID.fromString("00000000-0000-4000-a000-000000000102");

    public static final UUID SUPER_ADMIN = UUID.fromString("00000000-0000-4000-a000-000000000901");
    public static final UUID ADMIN = UUID.fromString("00000000-0000-4000-a000-000000000911");
    public static final UUID AGENT_NOUR = UUID.fromString("00000000-0000-4000-a000-000000000921");
    public static final UUID AGENT_KARIM = UUID.fromString("00000000-0000-4000-a000-000000000922");
    public static final UUID AGENT_PENDING = UUID.fromString("00000000-0000-4000-a000-000000000923");

    private DemoIds() {
    }
}
