package com.werkhaus.velvet.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

/** Lets new agents sign up into one organization. They still need approval. */
@Entity
@Table(name = "invite_code")
public class InviteCode {

    @Id
    private UUID id = UUID.randomUUID();

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    /** Stored normalized: upper case, no separators. Displayed as XXXXX-XXXXX. */
    @Column(nullable = false, length = 16, unique = true)
    private String code;

    @Column(length = 80)
    private String label;

    @Column(nullable = false, length = 16)
    private String role = "AGENT";

    @Column(name = "max_uses")
    private Integer maxUses;

    @Column(nullable = false)
    private int uses;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "created_by", nullable = false)
    private UUID createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected InviteCode() {
    }

    public InviteCode(UUID organizationId, String code, String label, Integer maxUses, Instant expiresAt, UUID createdBy) {
        this.organizationId = organizationId;
        this.code = normalize(code);
        this.label = label;
        this.maxUses = maxUses;
        this.expiresAt = expiresAt;
        this.createdBy = createdBy;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    /** "abcde-12345 " → "ABCDE12345": what people type is forgiving, what we store is canonical. */
    public static String normalize(String raw) {
        return raw == null ? "" : raw.replaceAll("[\\s\\-]", "").toUpperCase(Locale.ROOT);
    }

    public static String display(String normalized) {
        return normalized.length() == 10 ? normalized.substring(0, 5) + "-" + normalized.substring(5) : normalized;
    }

    public boolean isUsableAt(Instant now) {
        return revokedAt == null
                && (expiresAt == null || now.isBefore(expiresAt))
                && (maxUses == null || uses < maxUses);
    }

    public void revoke(Instant at) {
        if (revokedAt == null) {
            revokedAt = at;
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public Integer getMaxUses() {
        return maxUses;
    }

    public int getUses() {
        return uses;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
