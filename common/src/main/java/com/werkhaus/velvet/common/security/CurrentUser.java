package com.werkhaus.velvet.common.security;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Entry point for "who is calling and which organization are they acting in".
 * <p>
 * Every org-scoped repository call takes {@link #organizationId()}; it is <b>never</b> read from a
 * request body or path. ADMIN/AGENT always get their own organization. SUPER_ADMIN chooses one per
 * request with the {@value #ORGANIZATION_HEADER} header and is still scoped to that single org.
 */
public class CurrentUser {

    public static final String ORGANIZATION_HEADER = "X-Organization-Id";

    public Optional<VelvetPrincipal> find() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof VelvetPrincipal p) {
            return Optional.of(p);
        }
        return Optional.empty();
    }

    public VelvetPrincipal principal() {
        return find().orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
    }

    /** The organization this request acts in. */
    public UUID organizationId() {
        VelvetPrincipal p = principal();
        if (!p.isSuperAdmin()) {
            return p.organizationId().orElseThrow();
        }
        return superAdminTargetOrganization()
                .orElseThrow(() -> new ApiException(ErrorCode.VALIDATION_FAILED,
                        "Super admin must choose an organization",
                        Map.of(ORGANIZATION_HEADER, "header is required")));
    }

    /** True when a SUPER_ADMIN is acting inside an organization: such actions are always audited. */
    public boolean isActingAsSuperAdmin() {
        return find().map(VelvetPrincipal::isSuperAdmin).orElse(false);
    }

    private Optional<UUID> superAdminTargetOrganization() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs)) {
            return Optional.empty();
        }
        HttpServletRequest request = attrs.getRequest();
        String header = request.getHeader(ORGANIZATION_HEADER);
        if (header == null || header.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(header.trim()));
        } catch (IllegalArgumentException e) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, null,
                    Map.of(ORGANIZATION_HEADER, "must be a UUID"));
        }
    }
}
