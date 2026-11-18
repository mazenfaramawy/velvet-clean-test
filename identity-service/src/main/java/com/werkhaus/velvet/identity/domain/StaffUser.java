package com.werkhaus.velvet.identity.domain;

import com.werkhaus.velvet.common.persistence.BaseEntity;
import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.common.security.Role;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** A staff account. Guests never have one. */
@Entity
@Table(name = "staff_user")
public class StaffUser extends BaseEntity {

    /** Null only for SUPER_ADMIN. */
    @Column(name = "organization_id")
    private UUID organizationId;

    @Column(nullable = false, length = 254, unique = true)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(length = 20)
    private String phone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Role role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private StaffStatus status;

    /** Bumped on deactivation/password change; refresh fails for sessions issued before. */
    @Column(name = "token_version", nullable = false)
    private int tokenVersion;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    /** Consecutive wrong passwords; reset on a successful sign-in. */
    @Column(name = "failed_login_count", nullable = false)
    private int failedLoginCount;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "approved_by")
    private UUID approvedBy;

    @OneToMany(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private Set<VenueAssignment> venueAssignments = new LinkedHashSet<>();

    protected StaffUser() {
    }

    private StaffUser(UUID organizationId, String email, String passwordHash, String fullName, String phone,
                      Role role, StaffStatus status) {
        this.organizationId = organizationId;
        this.email = email;
        this.passwordHash = passwordHash;
        this.fullName = fullName;
        this.phone = phone;
        this.role = role;
        this.status = status;
    }

    public static StaffUser superAdmin(String email, String passwordHash, String fullName) {
        return new StaffUser(null, email, passwordHash, fullName, null, Role.SUPER_ADMIN, StaffStatus.ACTIVE);
    }

    /** Admins are created by a SUPER_ADMIN (or another admin) and are active immediately. */
    public static StaffUser admin(UUID organizationId, String email, String passwordHash, String fullName, String phone) {
        return new StaffUser(organizationId, email, passwordHash, fullName, phone, Role.ADMIN, StaffStatus.ACTIVE);
    }

    /** Agents sign up with an invite code and wait for approval. */
    public static StaffUser pendingAgent(UUID organizationId, String email, String passwordHash, String fullName, String phone) {
        return new StaffUser(organizationId, email, passwordHash, fullName, phone, Role.AGENT, StaffStatus.PENDING);
    }

    public StaffUser withFixedId(UUID id) {
        assignId(id);
        return this;
    }

    // --- behaviour --------------------------------------------------------------------------

    public void approve(UUID approverId, Instant at) {
        if (status != StaffStatus.PENDING) {
            throw new ApiException(ErrorCode.CONFLICT, "Only pending accounts can be approved");
        }
        status = StaffStatus.ACTIVE;
        approvedAt = at;
        approvedBy = approverId;
    }

    public void deactivate() {
        if (status == StaffStatus.DEACTIVATED) {
            throw new ApiException(ErrorCode.CONFLICT, "Account is already deactivated");
        }
        status = StaffStatus.DEACTIVATED;
        tokenVersion++;
    }

    public void reactivate() {
        if (status != StaffStatus.DEACTIVATED) {
            throw new ApiException(ErrorCode.CONFLICT, "Only deactivated accounts can be reactivated");
        }
        status = StaffStatus.ACTIVE;
    }

    /** Replaces the agent's venues. ADMINs see every venue, so they hold no assignments. */
    public void assignVenues(Collection<UUID> venueIds) {
        if (role != Role.AGENT) {
            throw new ApiException(ErrorCode.CONFLICT, "Only agents are assigned to venues; admins see every venue");
        }
        Set<UUID> wanted = new LinkedHashSet<>(venueIds);
        venueAssignments.removeIf(a -> !wanted.contains(a.getVenueId()));
        Set<UUID> existing = venueIds();
        wanted.stream().filter(v -> !existing.contains(v))
                .forEach(v -> venueAssignments.add(new VenueAssignment(this, v)));
    }

    public void recordLogin(Instant at) {
        lastLoginAt = at;
        failedLoginCount = 0;
        lockedUntil = null;
    }

    public boolean isLockedAt(Instant now) {
        return lockedUntil != null && now.isBefore(lockedUntil);
    }

    /**
     * Counts a wrong password. On the {@code maxAttempts}-th consecutive failure the account locks
     * for {@code lockFor}; the counter restarts so the next lock needs a full new run of failures.
     *
     * @return true if this failure locked the account
     */
    public boolean registerFailedLogin(Instant now, int maxAttempts, java.time.Duration lockFor) {
        failedLoginCount++;
        if (failedLoginCount >= maxAttempts) {
            failedLoginCount = 0;
            lockedUntil = now.plus(lockFor);
            return true;
        }
        return false;
    }

    /** ADMIN override for a locked colleague. */
    public void unlock() {
        failedLoginCount = 0;
        lockedUntil = null;
    }

    public Instant getLockedUntil() {
        return lockedUntil;
    }

    public void changePassword(String newHash) {
        passwordHash = newHash;
        tokenVersion++;
    }

    public void updateProfile(String fullName, String phone) {
        if (fullName != null) {
            this.fullName = fullName;
        }
        this.phone = phone;
    }

    // --- read -------------------------------------------------------------------------------

    public UUID getOrganizationId() {
        return organizationId;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getFullName() {
        return fullName;
    }

    public String getPhone() {
        return phone;
    }

    public Role getRole() {
        return role;
    }

    public StaffStatus getStatus() {
        return status;
    }

    public int getTokenVersion() {
        return tokenVersion;
    }

    public Instant getLastLoginAt() {
        return lastLoginAt;
    }

    public Instant getApprovedAt() {
        return approvedAt;
    }

    public UUID getApprovedBy() {
        return approvedBy;
    }

    public Set<UUID> venueIds() {
        return venueAssignments.stream().map(VenueAssignment::getVenueId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
