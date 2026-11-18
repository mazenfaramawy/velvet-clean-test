package com.werkhaus.velvet.venue.service;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.venue.domain.Area;
import com.werkhaus.velvet.venue.domain.AreaType;
import com.werkhaus.velvet.venue.domain.DiningTable;
import com.werkhaus.velvet.venue.domain.Venue;
import com.werkhaus.velvet.venue.repository.AreaRepository;
import com.werkhaus.velvet.venue.repository.DiningTableRepository;
import java.util.List;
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

    public FloorService(VenueService venues, AreaRepository areas, DiningTableRepository tables) {
        this.venues = venues;
        this.areas = areas;
        this.tables = tables;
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
