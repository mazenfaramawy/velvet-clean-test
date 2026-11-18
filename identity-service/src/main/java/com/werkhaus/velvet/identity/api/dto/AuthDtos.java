package com.werkhaus.velvet.identity.api.dto;

import com.werkhaus.velvet.common.security.Role;
import com.werkhaus.velvet.identity.domain.StaffStatus;
import com.werkhaus.velvet.identity.domain.StaffUser;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/** Request/response bodies for /api/auth. */
public final class AuthDtos {

    private AuthDtos() {
    }

    public record LoginRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(max = 72) String password) {
    }

    public record SignupRequest(
            @NotBlank @Size(max = 20) String inviteCode,
            @NotBlank @Size(min = 2, max = 120) String fullName,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 10, max = 72, message = "must be 10 to 72 characters") String password,
            @Pattern(regexp = "^\\+?[0-9 ()-]{6,20}$", message = "is not a valid phone number") String phone) {
    }

    public record SignupResponse(UUID id, StaffStatus status, String message) {
    }

    public record TokenResponse(String accessToken, String tokenType, long expiresIn, Instant expiresAt, MeResponse user) {
    }

    public record MeResponse(UUID id, String email, String fullName, String phone, Role role, StaffStatus status,
                             UUID organizationId, Set<UUID> venueIds, Instant lastLoginAt) {

        public static MeResponse of(StaffUser u) {
            return new MeResponse(u.getId(), u.getEmail(), u.getFullName(), u.getPhone(), u.getRole(), u.getStatus(),
                    u.getOrganizationId(), u.venueIds(), u.getLastLoginAt());
        }
    }
}
