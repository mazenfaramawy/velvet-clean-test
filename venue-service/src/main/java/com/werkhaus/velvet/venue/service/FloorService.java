package com.werkhaus.velvet.venue.service;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.venue.domain.Area;
import com.werkhaus.velvet.venue.domain.AreaType;
import com.werkhaus.velvet.venue.domain.DiningTable;
import com.werkhaus.velvet.venue.domain.Venue;
import com.werkhaus.velvet.venue.repository.AreaRepository;
import com.werkhaus.velvet.venue.repository.DiningTableRepository;
import com.werkhaus.velvet.venue.domain.AreaPlan;
import com.werkhaus.velvet.venue.domain.TableShape;
import com.werkhaus.velvet.venue.repository.AreaPlanMeta;
import com.werkhaus.velvet.venue.repository.AreaPlanRepository;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Areas and tables of a venue. Tables always sit in an area of the same venue. */
@Service
public class FloorService {

    private final VenueService venues;
    private final AreaRepository areas;
    private final DiningTableRepository tables;
    private final AreaPlanRepository plans;

    public FloorService(VenueService venues, AreaRepository areas, DiningTableRepository tables, AreaPlanRepository plans) {
        this.venues = venues;
        this.areas = areas;
        this.tables = tables;
        this.plans = plans;
    }

    // --- areas ------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<Area> areas(UUID venueId) {
        return areas.findByVenueIdOrderBySortOrderAscNameAsc(venues.get(venueId).getId());
    }

    @Transactional
    public Area createArea(UUID venueId, String name, AreaType type, Integer sortOrder) {
        Venue venue = venues.get(venueId);
        if (areas.existsByVenueIdAndNameIgnoreCase(venue.getId(), name.trim())) {
            throw new ApiException(ErrorCode.CONFLICT, "An area with this name exists", Map.of("name", "is already used"));
        }
        return areas.save(new Area(venue, name.trim(), type, sortOrder == null ? 0 : sortOrder));
    }

    @Transactional
    public Area updateArea(UUID venueId, UUID areaId, String name, AreaType type, Integer sortOrder) {
        Area area = area(venueId, areaId);
        if (name != null && !name.trim().equalsIgnoreCase(area.getName())
                && areas.existsByVenueIdAndNameIgnoreCase(area.getVenueId(), name.trim())) {
            throw new ApiException(ErrorCode.CONFLICT, "An area with this name exists", Map.of("name", "is already used"));
        }
        area.update(name == null ? null : name.trim(), type, sortOrder);
        return area;
    }

    /** An area can only be archived once it has no active tables. */
    @Transactional
    public void archiveArea(UUID venueId, UUID areaId) {
        Area area = area(venueId, areaId);
        if (tables.countByAreaIdAndActiveTrue(area.getId()) > 0) {
            throw new ApiException(ErrorCode.CONFLICT, "Move or archive this area's tables first");
        }
        area.archive();
    }

    public long activeTableCount(UUID areaId) {
        return tables.countByAreaIdAndActiveTrue(areaId);
    }

    // --- tables -----------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<DiningTable> tables(UUID venueId, UUID areaId, boolean includeArchived) {
        UUID venue = venues.get(venueId).getId();
        return tables.findByVenueIdOrderBySortOrderAscLabelAsc(venue).stream()
                .filter(t -> includeArchived || t.isActive())
                .filter(t -> areaId == null || t.getAreaId().equals(areaId))
                .toList();
    }

    @Transactional(readOnly = true)
    public DiningTable table(UUID venueId, UUID tableId) {
        UUID venue = venues.get(venueId).getId();
        return tables.findById(tableId).filter(t -> t.getVenueId().equals(venue))
                .orElseThrow(() -> ApiException.notFound("Table", tableId));
    }

    @Transactional
    public DiningTable createTable(UUID venueId, UUID areaId, String label, int minSeats, int maxSeats, Integer sortOrder) {
        Area area = activeArea(venueId, areaId);
        requireFreeLabel(area.getVenueId(), label.trim());
        return tables.save(new DiningTable(area, label.trim(), minSeats, maxSeats, sortOrder == null ? 0 : sortOrder));
    }

    @Transactional
    public DiningTable updateTable(UUID venueId, UUID tableId, UUID areaId, String label, Integer minSeats,
                                   Integer maxSeats, Integer sortOrder) {
        DiningTable table = table(venueId, tableId);
        if (areaId != null && !areaId.equals(table.getAreaId())) {
            table.moveTo(activeArea(venueId, areaId));
        }
        if (label != null && !label.trim().equalsIgnoreCase(table.getLabel())) {
            requireFreeLabel(table.getVenueId(), label.trim());
        }
        table.relabel(label == null ? null : label.trim(), sortOrder);
        if (minSeats != null || maxSeats != null) {
            table.resize(minSeats == null ? table.getMinSeats() : minSeats, maxSeats == null ? table.getMaxSeats() : maxSeats);
        }
        return table;
    }

    @Transactional
    public void archiveTable(UUID venueId, UUID tableId) {
        table(venueId, tableId).archive();
    }

    // --- floor plan -------------------------------------------------------------------------

    /** One table's spot in a layout save. */
    public record Placement(UUID tableId, BigDecimal x, BigDecimal y, BigDecimal width, BigDecimal height,
                            TableShape shape, Integer rotation) {
    }

    /** Largest drawing accepted, and the largest side in pixels. */
    public static final int MAX_PLAN_BYTES = 3 * 1024 * 1024;
    private static final int MAX_PLAN_SIDE = 6000;

    /** Drawing size and version per area, for the area list. */
    @Transactional(readOnly = true)
    public Map<UUID, AreaPlanMeta> planMeta(UUID venueId) {
        return plans.metaForVenue(venues.get(venueId).getId()).stream()
                .collect(Collectors.toMap(AreaPlanMeta::areaId, Function.identity()));
    }

    /**
     * Saves an area's whole layout in one go: the listed tables are placed where given, and every other
     * table of the area comes off the plan. All or nothing.
     */
    @Transactional
    public List<DiningTable> saveLayout(UUID venueId, UUID areaId, List<Placement> placements) {
        Area area = activeArea(venueId, areaId);
        Map<UUID, DiningTable> inArea = tables.findByVenueIdOrderBySortOrderAscLabelAsc(area.getVenueId()).stream()
                .filter(t -> t.isActive() && t.getAreaId().equals(area.getId()))
                .collect(Collectors.toMap(DiningTable::getId, Function.identity()));
        Set<UUID> seen = new HashSet<>();
        for (Placement p : placements) {
            DiningTable t = inArea.get(p.tableId());
            if (t == null) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, "A table in the layout isn't an active table of this area",
                        Map.of("tables", "unknown table " + p.tableId()));
            }
            if (!seen.add(t.getId())) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, "Table " + t.getLabel() + " is in the layout twice",
                        Map.of("tables", "duplicate table " + t.getLabel()));
            }
            t.place(p.x(), p.y(), p.width(), p.height(), p.shape(), p.rotation() == null ? 0 : p.rotation());
        }
        inArea.values().stream().filter(t -> !seen.contains(t.getId())).forEach(DiningTable::unplace);
        return inArea.values().stream()
                .sorted(Comparator.comparingInt(DiningTable::getSortOrder).thenComparing(DiningTable::getLabel))
                .toList();
    }

    @Transactional(readOnly = true)
    public AreaPlan plan(UUID venueId, UUID areaId) {
        Area area = area(venueId, areaId);
        return plans.findByAreaId(area.getId()).orElseThrow(() -> ApiException.notFound("Floor plan drawing", areaId));
    }

    /**
     * Stores (or replaces) an area's drawing. Only real PNG or JPEG images are kept: the bytes are decoded,
     * whatever the upload claims to be.
     */
    @Transactional
    public AreaPlanMeta uploadPlan(UUID venueId, UUID areaId, byte[] bytes) {
        Area area = activeArea(venueId, areaId);
        if (bytes == null || bytes.length == 0) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Choose an image", Map.of("file", "is empty"));
        }
        if (bytes.length > MAX_PLAN_BYTES) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "The image is over 3 MB", Map.of("file", "must be 3 MB or less"));
        }
        PlanImages.Decoded img = PlanImages.decode(bytes);
        if (img == null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Use a PNG or JPEG image", Map.of("file", "must be a PNG or JPEG"));
        }
        if (img.width() > MAX_PLAN_SIDE || img.height() > MAX_PLAN_SIDE) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "The image is too large",
                    Map.of("file", "must be at most " + MAX_PLAN_SIDE + " pixels on each side"));
        }
        AreaPlan plan = plans.findByAreaId(area.getId()).orElseGet(() -> new AreaPlan(area));
        plan.replace(img.contentType(), img.width(), img.height(), bytes);
        plan = plans.saveAndFlush(plan);
        return new AreaPlanMeta(area.getId(), plan.getWidthPx(), plan.getHeightPx(), plan.getUpdatedAt());
    }

    /** Removes the drawing; the tables keep their spots on a plain plan. */
    @Transactional
    public void deletePlan(UUID venueId, UUID areaId) {
        Area area = area(venueId, areaId);
        plans.findByAreaId(area.getId()).ifPresent(plans::delete);
    }

    private Area area(UUID venueId, UUID areaId) {
        UUID venue = venues.get(venueId).getId();
        return areas.findById(areaId).filter(a -> a.getVenueId().equals(venue))
                .orElseThrow(() -> ApiException.notFound("Area", areaId));
    }

    private Area activeArea(UUID venueId, UUID areaId) {
        Area area = area(venueId, areaId);
        if (!area.isActive()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, null, Map.of("areaId", "area is archived"));
        }
        return area;
    }

    private void requireFreeLabel(UUID venueId, String label) {
        if (tables.existsByVenueIdAndLabelIgnoreCase(venueId, label)) {
            throw new ApiException(ErrorCode.CONFLICT, "A table with this label exists", Map.of("label", "is already used"));
        }
    }
}
