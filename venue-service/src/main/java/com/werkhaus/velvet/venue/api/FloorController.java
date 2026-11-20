package com.werkhaus.velvet.venue.api;

import static com.werkhaus.velvet.venue.api.VenueController.ADMIN;
import static com.werkhaus.velvet.venue.api.VenueController.CAN_SEE_VENUE;

import com.werkhaus.velvet.venue.api.dto.FloorDtos.AreaRequest;
import com.werkhaus.velvet.venue.api.dto.FloorDtos.AreaResponse;
import com.werkhaus.velvet.venue.api.dto.FloorDtos.AreaUpdateRequest;
import com.werkhaus.velvet.venue.api.dto.FloorDtos.LayoutBody;
import com.werkhaus.velvet.venue.api.dto.FloorDtos.PlanResponse;
import com.werkhaus.velvet.venue.api.dto.FloorDtos.TableRequest;
import com.werkhaus.velvet.venue.api.dto.FloorDtos.TableResponse;
import com.werkhaus.velvet.venue.api.dto.FloorDtos.TableUpdateRequest;
import com.werkhaus.velvet.venue.service.FloorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/venues/{venueId}")
@Tag(name = "Areas & tables")
public class FloorController {

    private final FloorService floor;

    public FloorController(FloorService floor) {
        this.floor = floor;
    }

    @GetMapping("/areas")
    @PreAuthorize(CAN_SEE_VENUE)
    public List<AreaResponse> areas(@PathVariable UUID venueId) {
        var plans = floor.planMeta(venueId);
        return floor.areas(venueId).stream()
                .map(a -> AreaResponse.of(a, floor.activeTableCount(a.getId()), plans.get(a.getId()))).toList();
    }

    @PutMapping("/areas/{areaId}/layout")
    @PreAuthorize(ADMIN)
    @Operation(summary = "Save an area's floor plan layout: listed tables are placed, the area's other tables come off the plan")
    public List<TableResponse> saveLayout(@PathVariable UUID venueId, @PathVariable UUID areaId, @Valid @RequestBody LayoutBody b) {
        var placements = b.tables().stream().map(p -> new FloorService.Placement(p.tableId(), p.x(), p.y(), p.width(),
                p.height(), p.shape(), p.rotation())).toList();
        return floor.saveLayout(venueId, areaId, placements).stream().map(TableResponse::of).toList();
    }

    @GetMapping("/areas/{areaId}/plan")
    @PreAuthorize(CAN_SEE_VENUE)
    @Operation(summary = "The area's floor plan drawing (PNG or JPEG)")
    public ResponseEntity<byte[]> plan(@PathVariable UUID venueId, @PathVariable UUID areaId) {
        var plan = floor.plan(venueId, areaId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(plan.getContentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePrivate())
                .eTag(Long.toString(plan.getUpdatedAt().toEpochMilli(), 36))
                .header("X-Content-Type-Options", "nosniff")
                .body(plan.getImage());
    }

    @PutMapping(value = "/areas/{areaId}/plan", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(ADMIN)
    @Operation(summary = "Upload or replace the area's floor plan drawing (PNG or JPEG, up to 3 MB)")
    public PlanResponse uploadPlan(@PathVariable UUID venueId, @PathVariable UUID areaId,
                                   @RequestPart("file") MultipartFile file) throws IOException {
        return PlanResponse.of(floor.uploadPlan(venueId, areaId, file.getBytes()));
    }

    @DeleteMapping("/areas/{areaId}/plan")
    @PreAuthorize(ADMIN)
    @Operation(summary = "Remove the area's drawing; tables keep their spots on a plain plan")
    public ResponseEntity<Void> deletePlan(@PathVariable UUID venueId, @PathVariable UUID areaId) {
        floor.deletePlan(venueId, areaId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/areas")
    @PreAuthorize(ADMIN)
    @ResponseStatus(HttpStatus.CREATED)
    public AreaResponse createArea(@PathVariable UUID venueId, @Valid @RequestBody AreaRequest b) {
        return AreaResponse.of(floor.createArea(venueId, b.name(), b.type(), b.sortOrder()), 0);
    }

    @PatchMapping("/areas/{areaId}")
    @PreAuthorize(ADMIN)
    public AreaResponse updateArea(@PathVariable UUID venueId, @PathVariable UUID areaId,
                                   @Valid @RequestBody AreaUpdateRequest b) {
        var area = floor.updateArea(venueId, areaId, b.name(), b.type(), b.sortOrder());
        return AreaResponse.of(area, floor.activeTableCount(area.getId()));
    }

    @DeleteMapping("/areas/{areaId}")
    @PreAuthorize(ADMIN)
    @Operation(summary = "Archive an area (409 while it still has active tables)")
    public ResponseEntity<Void> archiveArea(@PathVariable UUID venueId, @PathVariable UUID areaId) {
        floor.archiveArea(venueId, areaId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/tables")
    @PreAuthorize(CAN_SEE_VENUE)
    public List<TableResponse> tables(@PathVariable UUID venueId,
                                      @RequestParam(required = false) UUID areaId,
                                      @RequestParam(defaultValue = "false") boolean includeArchived) {
        return floor.tables(venueId, areaId, includeArchived).stream().map(TableResponse::of).toList();
    }

    @GetMapping("/tables/{tableId}")
    @PreAuthorize(CAN_SEE_VENUE)
    public TableResponse table(@PathVariable UUID venueId, @PathVariable UUID tableId) {
        return TableResponse.of(floor.table(venueId, tableId));
    }

    @PostMapping("/tables")
    @PreAuthorize(ADMIN)
    @ResponseStatus(HttpStatus.CREATED)
    public TableResponse createTable(@PathVariable UUID venueId, @Valid @RequestBody TableRequest b) {
        return TableResponse.of(floor.createTable(venueId, b.areaId(), b.label(), b.minSeats(), b.maxSeats(), b.sortOrder()));
    }

    @PatchMapping("/tables/{tableId}")
    @PreAuthorize(ADMIN)
    public TableResponse updateTable(@PathVariable UUID venueId, @PathVariable UUID tableId,
                                     @Valid @RequestBody TableUpdateRequest b) {
        return TableResponse.of(floor.updateTable(venueId, tableId, b.areaId(), b.label(), b.minSeats(), b.maxSeats(),
                b.sortOrder()));
    }

    @DeleteMapping("/tables/{tableId}")
    @PreAuthorize(ADMIN)
    @Operation(summary = "Archive a table (existing reservations keep it; no new bookings)")
    public ResponseEntity<Void> archiveTable(@PathVariable UUID venueId, @PathVariable UUID tableId) {
        floor.archiveTable(venueId, tableId);
        return ResponseEntity.noContent().build();
    }
}
