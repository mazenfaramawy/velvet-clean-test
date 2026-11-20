package com.werkhaus.velvet.venue.repository;

import java.time.Instant;
import java.util.UUID;

/** An area drawing's pixel size and version, read without the image itself. */
public record AreaPlanMeta(UUID areaId, int widthPx, int heightPx, Instant updatedAt) {
}
