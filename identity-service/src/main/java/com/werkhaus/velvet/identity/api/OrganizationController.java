package com.werkhaus.velvet.identity.api;

import com.werkhaus.velvet.identity.api.dto.OrganizationDtos.CreateOrganizationRequest;
import com.werkhaus.velvet.identity.api.dto.OrganizationDtos.CreatedOrganizationResponse;
import com.werkhaus.velvet.identity.api.dto.OrganizationDtos.NewAdminRequest;
import com.werkhaus.velvet.identity.api.dto.OrganizationDtos.OrganizationResponse;
import com.werkhaus.velvet.identity.api.dto.OrganizationDtos.UpdateOrganizationRequest;
import com.werkhaus.velvet.identity.api.dto.StaffDtos.StaffResponse;
import com.werkhaus.velvet.identity.service.OrganizationService;
import com.werkhaus.velvet.identity.service.OrganizationService.NewAdmin;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Werkhaus operators manage tenants here. */
@RestController
@RequestMapping("/api/organizations")
@PreAuthorize("hasRole('SUPER_ADMIN')")
@Tag(name = "Organizations (super admin)")
public class OrganizationController {

    private final OrganizationService organizations;

    public OrganizationController(OrganizationService organizations) {
        this.organizations = organizations;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create an organization and its first ADMIN")
    public CreatedOrganizationResponse create(@Valid @RequestBody CreateOrganizationRequest body) {
        var created = organizations.create(body.name(), body.slug(), body.timezone(), toAdmin(body.admin())).value();
        return new CreatedOrganizationResponse(OrganizationResponse.of(created.organization()), StaffResponse.of(created.admin()));
    }

    @GetMapping
    @Operation(summary = "All organizations")
    public List<OrganizationResponse> list() {
        return organizations.list().stream().map(OrganizationResponse::of).toList();
    }

    @GetMapping("/{id}")
    public OrganizationResponse get(@PathVariable UUID id) {
        return OrganizationResponse.of(organizations.get(id));
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Rename, suspend or reactivate an organization")
    public OrganizationResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateOrganizationRequest body) {
        return OrganizationResponse.of(organizations.update(id, body.name(), body.status()).value());
    }

    @PostMapping("/{id}/admins")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add another ADMIN to an organization")
    public StaffResponse addAdmin(@PathVariable UUID id, @Valid @RequestBody NewAdminRequest body) {
        return StaffResponse.of(organizations.addAdmin(id, toAdmin(body)).value());
    }

    private static NewAdmin toAdmin(NewAdminRequest a) {
        return new NewAdmin(a.fullName(), a.email(), a.password(), a.phone());
    }
}
