package com.werkhaus.velvet.common.demo;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Fixed IDs for the demo data. Every service seeds its own schema, and there are no cross-schema
 * foreign keys, so the seeds agree on IDs through this class. Derived IDs (tables, slots, guests)
 * are name-based UUIDs, so they are stable across rebuilds.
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

    /** e.g. {@code derived("table", VENUE_LUNE, "T4")}: same input, same UUID, every time. */
    public static UUID derived(String kind, Object... parts) {
        StringBuilder key = new StringBuilder("velvet-demo:").append(kind);
        for (Object p : parts) {
            key.append(':').append(p);
        }
        return UUID.nameUUIDFromBytes(key.toString().getBytes(StandardCharsets.UTF_8));
    }

    public static UUID table(UUID venueId, String label) {
        return derived("table", venueId, label);
    }

    public static UUID area(UUID venueId, String name) {
        return derived("area", venueId, name);
    }

    public static UUID slot(UUID venueId, String name) {
        return derived("slot", venueId, name);
    }

    public static UUID guest(int number) {
        return derived("guest", number);
    }
}
