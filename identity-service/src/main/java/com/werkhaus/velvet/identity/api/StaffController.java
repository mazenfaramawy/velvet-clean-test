package com.werkhaus.velvet.identity.api;

import com.werkhaus.velvet.common.security.CurrentUser;
import com.werkhaus.velvet.common.security.Role;
import com.werkhaus.velvet.common.web.PageResponse;
import com.werkhaus.velvet.identity.api.dto.StaffDtos.ApproveStaffRequest;
import com.werkhaus.velvet.identity.api.dto.StaffDtos.AssignVenuesRequest;
import com.werkhaus.velvet.identity.api.dto.StaffDtos.AuditEntryResponse;
import com.werkhaus.velvet.identity.api.dto.StaffDtos.DeactivateRequest;
import com.werkhaus.velvet.identity.api.dto.StaffDtos.StaffResponse;
import com.werkhaus.velvet.identity.domain.StaffStatus;
import com.werkhaus.velvet.identity.service.StaffService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Staff approval and administration. ADMIN for their organization; SUPER_ADMIN via X-Organization-Id. */
@RestController
@RequestMapping("/api/staff")
@PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
@Tag(name = "Staff")
public class StaffController {

    private final StaffService staff;
    private final CurrentUser currentUser;

    public StaffController(StaffService staff, CurrentUser currentUser) {
        this.staff = staff;
        this.currentUser = currentUser;
    }

    @GetMapping
    @Operation(summary = "Staff in my organization (filter by status, role, name/email)")
    public PageResponse<StaffResponse> list(@RequestParam(required = false) StaffStatus status,
                                            @RequestParam(required = false) Role role,
                                            @RequestParam(required = false) String q,
                                            @PageableDefault(size = 20) Pageable pageable) {
        return PageResponse.of(staff.search(org(), status, role, q, pageable), StaffResponse::of);
    }

    @GetMapping("/{id}")
    public StaffResponse get(@PathVariable UUID id) {
        return StaffResponse.of(staff.get(org(), id));
    }

    @PostMapping("/{id}/approve")
    @Operation(summary = "Approve a PENDING sign-up (agents: with their venues)")
    public StaffResponse approve(@PathVariable UUID id, @Valid @RequestBody(required = false) ApproveStaffRequest body) {
        Set<UUID> venues = body == null || body.venueIds() == null ? Set.of() : body.venueIds();
        return StaffResponse.of(staff.approve(org(), id, venues).value());
    }

    @PutMapping("/{id}/venues")
    @Operation(summary = "Replace an agent's venues (takes effect at their next token refresh, ≤ 15 min)")
    public StaffResponse assignVenues(@PathVariable UUID id, @Valid @RequestBody AssignVenuesRequest body) {
        return StaffResponse.of(staff.assignVenues(org(), id, body.venueIds()).value());
    }

    @PostMapping("/{id}/deactivate")
    public StaffResponse deactivate(@PathVariable UUID id, @Valid @RequestBody(required = false) DeactivateRequest body) {
        return StaffResponse.of(staff.deactivate(org(), id, body == null ? null : body.reason()).value());
    }

    @PostMapping("/{id}/unlock")
    @Operation(summary = "Lift a sign-in lock after repeated wrong passwords")
    public StaffResponse unlock(@PathVariable UUID id) {
        return StaffResponse.of(staff.unlock(org(), id).value());
    }

    @PostMapping("/{id}/reactivate")
    public StaffResponse reactivate(@PathVariable UUID id) {
        return StaffResponse.of(staff.reactivate(org(), id).value());
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Reject a pending sign-up, or deactivate an active account")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        staff.delete(org(), id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/audit")
    @Operation(summary = "Audit trail of this account")
    public List<AuditEntryResponse> audit(@PathVariable UUID id) {
        return staff.auditTrail(org(), id).stream().map(AuditEntryResponse::of).toList();
    }

    private UUID org() {
        return currentUser.organizationId();
    }
}
