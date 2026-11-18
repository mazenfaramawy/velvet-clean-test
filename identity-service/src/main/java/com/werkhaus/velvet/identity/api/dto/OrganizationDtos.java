package com.werkhaus.velvet.identity.api.dto;

import com.werkhaus.velvet.identity.domain.Organization;
import com.werkhaus.velvet.identity.domain.OrganizationStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class OrganizationDtos {

    private OrganizationDtos() {
    }

    public record NewAdminRequest(
            @NotBlank @Size(min = 2, max = 120) String fullName,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 10, max = 72, message = "must be 10 to 72 characters") String password,
            @Pattern(regexp = "^\\+?[0-9 ()-]{6,20}$", message = "is not a valid phone number") String phone) {
    }

    public record CreateOrganizationRequest(
            @NotBlank @Size(min = 2, max = 120) String name,
            @NotBlank @Size(min = 2, max = 60)
            @Pattern(regexp = "^[a-z0-9]+(-[a-z0-9]+)*$", message = "use lower-case letters, digits and single dashes")
            String slug,
            @Size(max = 64) String timezone,
            @NotNull @Valid NewAdminRequest admin) {
    }

    public record UpdateOrganizationRequest(@Size(min = 2, max = 120) String name, OrganizationStatus status) {
    }

    public record OrganizationSettingsRequest(
            @Size(min = 2, max = 120) String name,
            @Size(max = 64) String timezone,
            @Min(1) @Max(50) Integer noShowBlacklistThreshold) {
    }

    public record OrganizationResponse(UUID id, String name, String slug, String timezone, OrganizationStatus status,
                                       int noShowBlacklistThreshold, Instant createdAt) {

        public static OrganizationResponse of(Organization o) {
            return new OrganizationResponse(o.getId(), o.getName(), o.getSlug(), o.getTimezone(), o.getStatus(),
                    o.getNoShowBlacklistThreshold(), o.getCreatedAt());
        }
    }

    public record CreatedOrganizationResponse(OrganizationResponse organization, StaffDtos.StaffResponse admin) {
    }

    /** What the public booking page may know about an organization. */
    public record PublicOrganizationResponse(UUID id, String name, String slug, String timezone) {

        public static PublicOrganizationResponse of(Organization o) {
            return new PublicOrganizationResponse(o.getId(), o.getName(), o.getSlug(), o.getTimezone());
        }
    }
}
