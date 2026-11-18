package com.werkhaus.velvet.identity.api;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.security.CurrentUser;
import com.werkhaus.velvet.common.security.VelvetPrincipal;
import com.werkhaus.velvet.identity.api.dto.OrganizationDtos.OrganizationResponse;
import com.werkhaus.velvet.identity.api.dto.OrganizationDtos.OrganizationSettingsRequest;
import com.werkhaus.velvet.identity.api.dto.OrganizationDtos.PublicOrganizationResponse;
import com.werkhaus.velvet.identity.service.OrganizationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** The caller's own organization (SUPER_ADMIN: the one named in X-Organization-Id). */
@RestController
@Tag(name = "Organization settings")
public class OrganizationSettingsController {

    private final OrganizationService organizations;
    private final CurrentUser currentUser;

    public OrganizationSettingsController(OrganizationService organizations, CurrentUser currentUser) {
        this.organizations = organizations;
        this.currentUser = currentUser;
    }

    @GetMapping("/api/organization/settings")
    @Operation(summary = "My organization's settings")
    public OrganizationResponse get() {
        return OrganizationResponse.of(organizations.get(currentUser.organizationId()));
    }

    @PatchMapping("/api/organization/settings")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
    @Operation(summary = "Change name, time zone or the no-show blacklist threshold (BR-09)")
    public OrganizationResponse update(@Valid @RequestBody OrganizationSettingsRequest body) {
        return OrganizationResponse.of(organizations.updateSettings(currentUser.organizationId(),
                body.name(), body.timezone(), body.noShowBlacklistThreshold()).value());
    }

    @GetMapping("/api/public/organizations/{slug}")
    @Operation(summary = "Public: organization name and time zone for the booking page")
    public PublicOrganizationResponse publicBySlug(@PathVariable String slug) {
        return PublicOrganizationResponse.of(organizations.getBySlug(slug));
    }

    /** For other services (called with the user's forwarded token). */
    @GetMapping("/internal/organizations/{id}")
    public OrganizationResponse internal(@PathVariable UUID id) {
        VelvetPrincipal p = currentUser.principal();
        if (!p.isSuperAdmin() && !p.organizationId().map(id::equals).orElse(false)) {
            throw ApiException.notFound("Organization", id);
        }
        return OrganizationResponse.of(organizations.get(id));
    }
}
