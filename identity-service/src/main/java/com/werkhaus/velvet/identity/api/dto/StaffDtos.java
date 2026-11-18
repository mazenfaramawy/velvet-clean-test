package com.werkhaus.velvet.identity.api.dto;

import com.werkhaus.velvet.common.security.Role;
import com.werkhaus.velvet.identity.domain.AuditLogEntry;
import com.werkhaus.velvet.identity.domain.InviteCode;
import com.werkhaus.velvet.identity.domain.StaffStatus;
import com.werkhaus.velvet.identity.domain.StaffUser;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public final class StaffDtos {

    private StaffDtos() {
    }

    public record StaffResponse(UUID id, String email, String fullName, String phone, Role role, StaffStatus status,
                                Set<UUID> venueIds, Instant createdAt, Instant approvedAt, Instant lastLoginAt,
                                Instant lockedUntil) {

        public static StaffResponse of(StaffUser u) {
            return new StaffResponse(u.getId(), u.getEmail(), u.getFullName(), u.getPhone(), u.getRole(), u.getStatus(),
                    u.venueIds(), u.getCreatedAt(), u.getApprovedAt(), u.getLastLoginAt(), u.getLockedUntil());
        }
    }

    public record ApproveStaffRequest(@Size(max = 50) Set<@NotNull UUID> venueIds) {
    }

    public record AssignVenuesRequest(@NotNull @Size(max = 50) Set<@NotNull UUID> venueIds) {
    }

    public record DeactivateRequest(@Size(max = 500) String reason) {
    }

    public record AuditEntryResponse(Instant at, String entityType, UUID entityId, String actorType, UUID actorId,
                                     String from, String to, String reason) {

        public static AuditEntryResponse of(AuditLogEntry e) {
            return new AuditEntryResponse(e.getAt(), e.getEntityType(), e.getEntityId(), e.getActorType(), e.getActorId(),
                    e.getFromState(), e.getToState(), e.getReason());
        }
    }

    public record CreateInviteCodeRequest(
            @Size(max = 80) String label,
            @Min(1) @Max(1000) Integer maxUses,
            @Min(1) @Max(365) Integer expiresInDays) {
    }

    public record InviteCodeResponse(UUID id, String code, String label, Integer maxUses, int uses,
                                     Instant expiresAt, Instant revokedAt, boolean usable, Instant createdAt) {

        public static InviteCodeResponse of(InviteCode c, Instant now) {
            return new InviteCodeResponse(c.getId(), InviteCode.display(c.getCode()), c.getLabel(), c.getMaxUses(),
                    c.getUses(), c.getExpiresAt(), c.getRevokedAt(), c.isUsableAt(now), c.getCreatedAt());
        }
    }
}
