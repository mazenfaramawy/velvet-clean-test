package com.werkhaus.velvet.venue.api.dto;

import com.werkhaus.velvet.venue.domain.Area;
import com.werkhaus.velvet.venue.domain.AreaType;
import com.werkhaus.velvet.venue.domain.DiningTable;
import com.werkhaus.velvet.venue.domain.TableShape;
import com.werkhaus.velvet.venue.repository.AreaPlanMeta;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public final class FloorDtos {

    private FloorDtos() {
    }

    public record AreaRequest(@NotBlank @Size(max = 60) String name, @NotNull AreaType type, @Min(0) Integer sortOrder) {
    }

    public record AreaUpdateRequest(@Size(min = 1, max = 60) String name, AreaType type, @Min(0) Integer sortOrder) {
    }

    /** The area's drawing: pixel size (the plan keeps these proportions) and a version for caching. */
    public record PlanResponse(int width, int height, String version) {

        public static PlanResponse of(AreaPlanMeta m) {
            return m == null ? null : new PlanResponse(m.widthPx(), m.heightPx(), Long.toString(m.updatedAt().toEpochMilli(), 36));
        }
    }

    public record AreaResponse(UUID id, String name, AreaType type, int sortOrder, boolean active, long activeTables,
                               PlanResponse plan) {

        public static AreaResponse of(Area a, long activeTables) {
            return of(a, activeTables, null);
        }

        public static AreaResponse of(Area a, long activeTables, AreaPlanMeta plan) {
            return new AreaResponse(a.getId(), a.getName(), a.getType(), a.getSortOrder(), a.isActive(), activeTables,
                    PlanResponse.of(plan));
        }
    }

    /** One table's spot, in % of the plan. Tables of the area left out of a layout come off the plan. */
    public record PlacementBody(
            @NotNull UUID tableId,
            @NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal x,
            @NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal y,
            @NotNull @DecimalMin("1") @DecimalMax("60") BigDecimal width,
            @NotNull @DecimalMin("1") @DecimalMax("60") BigDecimal height,
            TableShape shape,
            @Min(0) @Max(359) Integer rotation) {
    }

    public record LayoutBody(@NotNull @Size(max = 300) List<@Valid PlacementBody> tables) {
    }

    public record TableRequest(
            @NotNull UUID areaId,
            @NotBlank @Size(max = 20) String label,
            @NotNull @Min(1) @Max(50) Integer minSeats,
            @NotNull @Min(1) @Max(50) Integer maxSeats,
            @Min(0) Integer sortOrder) {
    }

    public record TableUpdateRequest(
            UUID areaId,
            @Size(min = 1, max = 20) String label,
            @Min(1) @Max(50) Integer minSeats,
            @Min(1) @Max(50) Integer maxSeats,
            @Min(0) Integer sortOrder) {
    }

    /** {@code x, y, width, height}: the table's spot on its area's plan in %, all null when it isn't placed. */
    public record TableResponse(UUID id, UUID areaId, String label, int minSeats, int maxSeats, int sortOrder, boolean active,
                                BigDecimal x, BigDecimal y, BigDecimal width, BigDecimal height, TableShape shape, int rotation) {

        public static TableResponse of(DiningTable t) {
            return new TableResponse(t.getId(), t.getAreaId(), t.getLabel(), t.getMinSeats(), t.getMaxSeats(),
                    t.getSortOrder(), t.isActive(), t.getPosX(), t.getPosY(), t.getWidth(), t.getHeight(), t.getShape(),
                    t.getRotation());
        }
    }
}
