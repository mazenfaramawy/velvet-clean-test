package com.werkhaus.velvet.reservation.api;

import com.werkhaus.velvet.common.web.PageResponse;
import com.werkhaus.velvet.reservation.api.dto.ReservationDtos.ApproveBody;
import com.werkhaus.velvet.reservation.api.dto.ReservationDtos.AuditEntryResponse;
import com.werkhaus.velvet.reservation.api.dto.ReservationDtos.CancelBody;
import com.werkhaus.velvet.reservation.api.dto.ReservationDtos.CheckInBody;
import com.werkhaus.velvet.reservation.api.dto.ReservationDtos.DeclineBody;
import com.werkhaus.velvet.reservation.api.dto.ReservationDtos.NoShowResponse;
import com.werkhaus.velvet.reservation.api.dto.ReservationDtos.NotificationResponse;
import com.werkhaus.velvet.reservation.api.dto.ReservationDtos.PreviewResponse;
import com.werkhaus.velvet.reservation.api.dto.ReservationDtos.ReservationResponse;
import com.werkhaus.velvet.reservation.api.dto.ReservationDtos.TableBody;
import com.werkhaus.velvet.reservation.api.dto.ReservationDtos.UpdateBody;
import com.werkhaus.velvet.reservation.service.LifecycleService;
import com.werkhaus.velvet.reservation.service.ReservationQueries;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * One reservation. Each status change is its own action (approve, decline, check-in, no-show,
 * complete, cancel) so its rules and body are explicit. Agents: assigned venues only (403 otherwise).
 */
@RestController
@PreAuthorize("hasAnyRole('ADMIN','AGENT','SUPER_ADMIN')")
@Tag(name = "Reservation actions")
public class ReservationController {

    private final ReservationQueries queries;
    private final LifecycleService lifecycle;

    public ReservationController(ReservationQueries queries, LifecycleService lifecycle) {
        this.queries = queries;
        this.lifecycle = lifecycle;
    }

    @GetMapping("/api/reservations/{id}")
    public ReservationResponse get(@PathVariable UUID id) {
        return ReservationResponse.of(queries.get(id));
    }

    @GetMapping("/api/reservations/{id}/audit")
    @Operation(summary = "Audit trail: every status change, who, when and why")
    public List<AuditEntryResponse> audit(@PathVariable UUID id) {
        return queries.auditTrail(id).stream().map(AuditEntryResponse::of).toList();
    }

    @GetMapping("/api/reservations/{id}/notifications")
    @Operation(summary = "Messages sent to the guest for this reservation")
    public List<NotificationResponse> notifications(@PathVariable UUID id) {
        return queries.notifications(id).stream().map(NotificationResponse::of).toList();
    }

    @PostMapping("/api/reservations/{id}/approve")
    @Operation(summary = "REQUESTED → CONFIRMED on a table (409 BR-03/BR-07, 400 BR-04, 403 BR-06)")
    public ReservationResponse approve(@PathVariable UUID id, @Valid @RequestBody ApproveBody b) {
        return ReservationResponse.of(lifecycle.approve(id, b.tableId()));
    }

    @PostMapping("/api/reservations/{id}/decline")
    @Operation(summary = "REQUESTED → DECLINED (409 BR-07)")
    public ReservationResponse decline(@PathVariable UUID id, @Valid @RequestBody DeclineBody b) {
        return ReservationResponse.of(lifecycle.decline(id, b.reason()));
    }

    @PostMapping("/api/reservations/{id}/check-in")
    @Operation(summary = "CONFIRMED → ARRIVED with attendance (400 BR-10)")
    public ReservationResponse checkIn(@PathVariable UUID id, @Valid @RequestBody CheckInBody b) {
        return ReservationResponse.of(lifecycle.checkIn(id, b.attendedMale(), b.attendedFemale(), b.tableId()));
    }

    @PostMapping("/api/reservations/{id}/no-show")
    @Operation(summary = "CONFIRMED → NO_SHOW after the grace period (409 BR-08); may auto-blacklist (BR-09)")
    public NoShowResponse noShow(@PathVariable UUID id) {
        var outcome = lifecycle.noShow(id);
        return new NoShowResponse(ReservationResponse.of(outcome.reservation()), outcome.guestAutoBlacklisted());
    }

    @PostMapping("/api/reservations/{id}/complete")
    @Operation(summary = "ARRIVED → COMPLETED (table released)")
    public ReservationResponse complete(@PathVariable UUID id) {
        return ReservationResponse.of(lifecycle.complete(id));
    }

    @PostMapping("/api/reservations/{id}/cancel")
    @Operation(summary = "Cancel with an admin-written message (agents: before the slot starts; admins: any time)")
    public ReservationResponse cancel(@PathVariable UUID id, @Valid @RequestBody CancelBody b) {
        return ReservationResponse.of(lifecycle.cancelByStaff(id, b.templateId()));
    }

    @GetMapping("/api/reservations/{id}/cancel-preview")
    @Operation(summary = "The exact message the guest would receive with this template")
    public PreviewResponse cancelPreview(@PathVariable UUID id, @RequestParam UUID templateId) {
        var rendered = lifecycle.previewCancellation(id, templateId);
        var r = queries.get(id);
        return new PreviewResponse(templateId, rendered.template().getTitle(), r.getGuestEmail(), rendered.subject(),
                rendered.body());
    }

    @PutMapping("/api/reservations/{id}/table")
    @Operation(summary = "Assign or move the table (409 BR-03, 400 BR-04)")
    public ReservationResponse table(@PathVariable UUID id, @Valid @RequestBody TableBody b) {
        return ReservationResponse.of(lifecycle.assignTable(id, b.tableId()));
    }

    @PatchMapping("/api/reservations/{id}")
    @Operation(summary = "Staff note and arrival time (within the slot)")
    public ReservationResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateBody b) {
        return ReservationResponse.of(lifecycle.updateDetails(id, b.staffNote(), b.arrivalTime()));
    }

    @GetMapping("/api/guests/{guestId}/reservations")
    @Operation(summary = "A guest's reservation history")
    public PageResponse<ReservationResponse> byGuest(@PathVariable UUID guestId, @PageableDefault(size = 20) Pageable pageable) {
        return PageResponse.of(queries.byGuest(guestId, pageable), ReservationResponse::of);
    }
}
