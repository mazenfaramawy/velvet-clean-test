package com.werkhaus.velvet.identity.service;

import com.werkhaus.velvet.common.audit.AuditActor;
import com.werkhaus.velvet.common.audit.Audited;
import com.werkhaus.velvet.common.audit.AuditedResult;
import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.common.security.Role;
import com.werkhaus.velvet.identity.domain.AuditLogEntry;
import com.werkhaus.velvet.identity.domain.StaffStatus;
import com.werkhaus.velvet.identity.domain.StaffUser;
import com.werkhaus.velvet.identity.repository.AuditLogRepository;
import com.werkhaus.velvet.identity.repository.RefreshTokenRepository;
import com.werkhaus.velvet.identity.repository.StaffUserRepository;
import java.time.Clock;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Staff administration inside one organization. Every lookup is by (id, organizationId), so an
 * ADMIN can never see or touch another organization's people: they simply don't exist (404).
 */
@Service
public class StaffService {

    private final StaffUserRepository staff;
    private final RefreshTokenRepository refreshTokens;
    private final AuditLogRepository auditLog;
    private final VenueOwnershipVerifier venues;
    private final AuditActor actor;
    private final Clock clock;

    public StaffService(StaffUserRepository staff, RefreshTokenRepository refreshTokens, AuditLogRepository auditLog,
                        VenueOwnershipVerifier venues, AuditActor actor, Clock clock) {
        this.staff = staff;
        this.refreshTokens = refreshTokens;
        this.auditLog = auditLog;
        this.venues = venues;
        this.actor = actor;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<StaffUser> search(UUID organizationId, StaffStatus status, Role role, String query, Pageable pageable) {
        String q = query == null || query.isBlank() ? null : query.trim();
        return staff.search(organizationId, status, role, q, pageable);
    }

    @Transactional(readOnly = true)
    public StaffUser get(UUID organizationId, UUID id) {
        return staff.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> ApiException.notFound("Staff member", id));
    }

    /** PENDING → ACTIVE. Agents must be given at least one venue at the same time. */
    @Audited
    @Transactional
    public AuditedResult<StaffUser> approve(UUID organizationId, UUID id, Set<UUID> venueIds) {
        StaffUser user = get(organizationId, id);
        if (user.getRole() == Role.AGENT) {
            requireVenues(venueIds);
            venues.verify(organizationId, venueIds);
            user.assignVenues(venueIds);
        }
        user.approve(actor.userId(), clock.instant());
        return AuditedResult.of(user, actor.event(organizationId, "StaffUser", id, "PENDING", "ACTIVE",
                "approved; venues " + user.venueIds()));
    }

    @Audited
    @Transactional
    public AuditedResult<StaffUser> assignVenues(UUID organizationId, UUID id, Set<UUID> venueIds) {
        StaffUser user = get(organizationId, id);
        Set<UUID> before = user.venueIds();
        venues.verify(organizationId, venueIds);
        user.assignVenues(venueIds);
        return AuditedResult.of(user, actor.event(organizationId, "StaffUser", id, null, null,
                "venues " + before + " -> " + user.venueIds()));
    }

    /** Ends access immediately for new sessions and revokes refresh tokens. History is kept. */
    @Audited
    @Transactional
    public AuditedResult<StaffUser> deactivate(UUID organizationId, UUID id, String reason) {
        StaffUser user = get(organizationId, id);
        refuseSelf(user);
        StaffStatus before = user.getStatus();
        user.deactivate();
        refreshTokens.revokeAllForUser(user.getId(), clock.instant());
        return AuditedResult.of(user, actor.event(organizationId, "StaffUser", id, before.name(), "DEACTIVATED", reason));
    }

    @Audited
    @Transactional
    public AuditedResult<StaffUser> unlock(UUID organizationId, UUID id) {
        StaffUser user = get(organizationId, id);
        user.unlock();
        return AuditedResult.of(user, actor.event(organizationId, "StaffUser", id, "LOCKED", "UNLOCKED", null));
    }

    @Audited
    @Transactional
    public AuditedResult<StaffUser> reactivate(UUID organizationId, UUID id) {
        StaffUser user = get(organizationId, id);
        user.reactivate();
        return AuditedResult.of(user, actor.event(organizationId, "StaffUser", id, "DEACTIVATED", "ACTIVE", null));
    }

    /**
     * DELETE: a PENDING sign-up is rejected and removed; anyone who has worked is deactivated
     * instead, so their name stays attached to the bookings and audit entries they made.
     */
    @Audited
    @Transactional
    public AuditedResult<Boolean> delete(UUID organizationId, UUID id) {
        StaffUser user = get(organizationId, id);
        refuseSelf(user);
        if (user.getStatus() == StaffStatus.PENDING) {
            staff.delete(user);
            return AuditedResult.of(true, actor.event(organizationId, "StaffUser", id, "PENDING", "REJECTED",
                    "sign-up rejected"));
        }
        if (user.getStatus() == StaffStatus.DEACTIVATED) {
            return AuditedResult.of(false);
        }
        user.deactivate();
        refreshTokens.revokeAllForUser(user.getId(), clock.instant());
        return AuditedResult.of(false, actor.event(organizationId, "StaffUser", id, "ACTIVE", "DEACTIVATED", "deleted"));
    }

    @Transactional(readOnly = true)
    public List<AuditLogEntry> auditTrail(UUID organizationId, UUID id) {
        get(organizationId, id); // 404 if not in this organization
        return auditLog.findByEntityIdOrderByAtAsc(id);
    }

    private void refuseSelf(StaffUser user) {
        if (user.getId().equals(actor.userId())) {
            throw new ApiException(ErrorCode.CONFLICT, "You cannot remove your own account");
        }
    }

    private static void requireVenues(Set<UUID> venueIds) {
        if (venueIds == null || new LinkedHashSet<>(venueIds).isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Assign at least one venue to approve an agent",
                    java.util.Map.of("venueIds", "must contain at least one venue"));
        }
    }

}
