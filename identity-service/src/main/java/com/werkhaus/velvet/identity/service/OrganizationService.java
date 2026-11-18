package com.werkhaus.velvet.identity.service;

import com.werkhaus.velvet.common.audit.AuditActor;
import com.werkhaus.velvet.common.audit.Audited;
import com.werkhaus.velvet.common.audit.AuditedResult;
import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.identity.domain.Organization;
import com.werkhaus.velvet.identity.domain.OrganizationStatus;
import com.werkhaus.velvet.identity.domain.StaffUser;
import com.werkhaus.velvet.identity.repository.OrganizationRepository;
import com.werkhaus.velvet.identity.repository.RefreshTokenRepository;
import com.werkhaus.velvet.identity.repository.StaffUserRepository;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Organizations (tenants). Creating one also creates its first ADMIN, so it is usable immediately. */
@Service
public class OrganizationService {

    public static final String DEFAULT_TIMEZONE = "Africa/Cairo";

    private final OrganizationRepository organizations;
    private final StaffUserRepository staff;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final AuditActor actor;
    private final Clock clock;

    public OrganizationService(OrganizationRepository organizations, StaffUserRepository staff,
                               RefreshTokenRepository refreshTokens, PasswordEncoder passwordEncoder,
                               AuditActor actor, Clock clock) {
        this.organizations = organizations;
        this.staff = staff;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.actor = actor;
        this.clock = clock;
    }

    public record NewAdmin(String fullName, String email, String password, String phone) {
    }

    public record Created(Organization organization, StaffUser admin) {
    }

    @Audited
    @Transactional
    public AuditedResult<Created> create(String name, String slug, String timezone, NewAdmin admin) {
        String zone = validZone(timezone == null || timezone.isBlank() ? DEFAULT_TIMEZONE : timezone);
        if (organizations.existsBySlug(slug)) {
            throw new ApiException(ErrorCode.CONFLICT, "Slug is already taken", Map.of("slug", "is already taken"));
        }
        Organization org = organizations.save(new Organization(name.trim(), slug, zone));
        StaffUser user = staff.save(newAdmin(org.getId(), admin));
        return AuditedResult.of(new Created(org, user),
                actor.event(org.getId(), "Organization", org.getId(), null, OrganizationStatus.ACTIVE.name(), "created"),
                actor.event(org.getId(), "StaffUser", user.getId(), null, "ACTIVE", "first admin created"));
    }

    @Audited
    @Transactional
    public AuditedResult<StaffUser> addAdmin(UUID organizationId, NewAdmin admin) {
        Organization org = get(organizationId);
        StaffUser user = staff.save(newAdmin(org.getId(), admin));
        return AuditedResult.of(user, actor.event(org.getId(), "StaffUser", user.getId(), null, "ACTIVE", "admin created"));
    }

    @Transactional(readOnly = true)
    public List<Organization> list() {
        return organizations.findAll(Sort.by("name"));
    }

    @Transactional(readOnly = true)
    public Organization get(UUID id) {
        return organizations.findById(id).orElseThrow(() -> ApiException.notFound("Organization", id));
    }

    @Transactional(readOnly = true)
    public Organization getBySlug(String slug) {
        return organizations.findBySlug(slug)
                .filter(Organization::isActive)
                .orElseThrow(() -> ApiException.notFound("Organization", slug));
    }

    /** SUPER_ADMIN only: rename, suspend or reactivate a tenant. Suspension ends every session. */
    @Audited
    @Transactional
    public AuditedResult<Organization> update(UUID id, String name, OrganizationStatus status) {
        Organization org = get(id);
        OrganizationStatus before = org.getStatus();
        if (name != null && !name.isBlank()) {
            org.rename(name.trim());
        }
        if (status != null && status != before) {
            org.changeStatus(status);
            if (status == OrganizationStatus.SUSPENDED) {
                // Nobody in a suspended org can refresh; access tokens expire within their short TTL.
                refreshTokens.revokeAllForOrganization(org.getId(), clock.instant());
            }
        }
        return AuditedResult.of(org, actor.event(org.getId(), "Organization", org.getId(), before.name(),
                org.getStatus().name(), status == null ? "updated" : "status changed"));
    }

    /** ADMIN (own org) or SUPER_ADMIN (chosen org): name, timezone, no-show threshold (BR-09). */
    @Audited
    @Transactional
    public AuditedResult<Organization> updateSettings(UUID id, String name, String timezone, Integer noShowThreshold) {
        Organization org = get(id);
        if (name != null && !name.isBlank()) {
            org.rename(name.trim());
        }
        if (timezone != null) {
            org.changeTimezone(validZone(timezone));
        }
        String reason = "settings updated";
        if (noShowThreshold != null && noShowThreshold != org.getNoShowBlacklistThreshold()) {
            reason = "no-show threshold " + org.getNoShowBlacklistThreshold() + " -> " + noShowThreshold;
            org.changeNoShowBlacklistThreshold(noShowThreshold);
        }
        return AuditedResult.of(org, actor.event(org.getId(), "Organization", org.getId(), null, null, reason));
    }

    private StaffUser newAdmin(UUID organizationId, NewAdmin admin) {
        String email = Emails.normalize(admin.email());
        if (staff.existsByEmail(email)) {
            throw new ApiException(ErrorCode.CONFLICT, "Email is already registered", Map.of("email", "is already registered"));
        }
        return StaffUser.admin(organizationId, email, passwordEncoder.encode(admin.password()),
                admin.fullName().trim(), admin.phone());
    }

    private static String validZone(String zone) {
        try {
            return ZoneId.of(zone).getId();
        } catch (DateTimeException e) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, null, Map.of("timezone", "is not a valid IANA time zone"));
        }
    }
}
