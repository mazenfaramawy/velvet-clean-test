package com.werkhaus.velvet.venue.api.dto;

import com.werkhaus.velvet.venue.domain.Area;
import com.werkhaus.velvet.venue.domain.AreaType;
import com.werkhaus.velvet.venue.domain.DiningTable;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public final class FloorDtos {

    private FloorDtos() {
    }

    public record AreaRequest(@NotBlank @Size(max = 60) String name, @NotNull AreaType type, @Min(0) Integer sortOrder) {
    }

    public record AreaUpdateRequest(@Size(min = 1, max = 60) String name, AreaType type, @Min(0) Integer sortOrder) {
    }

    public record AreaResponse(UUID id, String name, AreaType type, int sortOrder, boolean active, long activeTables) {

        public static AreaResponse of(Area a, long activeTables) {
            return new AreaResponse(a.getId(), a.getName(), a.getType(), a.getSortOrder(), a.isActive(), activeTables);
        }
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

    public record TableResponse(UUID id, UUID areaId, String label, int minSeats, int maxSeats, int sortOrder, boolean active) {

        public static TableResponse of(DiningTable t) {
            return new TableResponse(t.getId(), t.getAreaId(), t.getLabel(), t.getMinSeats(), t.getMaxSeats(),
                    t.getSortOrder(), t.isActive());
        }
    }
}
