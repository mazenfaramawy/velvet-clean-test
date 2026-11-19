package com.werkhaus.velvet.event.domain;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

/**
 * Entry for one guest (admitting one or more people) to one event. The QR carries a 256-bit random
 * token; the 8-character code is the fallback typed at the door. Check-in itself is a conditional
 * UPDATE in {@code PassRepository} so it can succeed exactly once even under simultaneous scans.
 */
@Entity
@Table(name = "pass")
public class Pass extends BaseEntity {

    public static final String QR_PREFIX = "VELVET-PASS:";
    private static final String CODE_ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";
    private static final SecureRandom RANDOM = new SecureRandom();

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "event_id", nullable = false, updatable = false)
    private UUID eventId;

    @Column(name = "guest_id", nullable = false, updatable = false)
    private UUID guestId;

    @Column(name = "guest_name", nullable = false, length = 120)
    private String guestName;

    @Column(name = "guest_phone", nullable = false, length = 16)
    private String guestPhone;

    @Column(name = "guest_email", length = 254)
    private String guestEmail;

    @Column(nullable = false)
    private int admits;

    @Column(nullable = false, length = 8, updatable = false)
    private String code;

    @Column(nullable = false, length = 64, updatable = false)
    private String token;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private PassStatus status = PassStatus.ISSUED;

    @Column(name = "issued_by", updatable = false)
    private UUID issuedBy;

    @Column(name = "checked_in_at")
    private Instant checkedInAt;

    @Column(name = "checked_in_by")
    private UUID checkedInBy;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    protected Pass() {
    }

    public Pass(Event event, UUID guestId, String guestName, String guestPhone, String guestEmail, int admits,
                UUID issuedBy) {
        this.organizationId = event.getOrganizationId();
        this.eventId = event.getId();
        this.guestId = guestId;
        this.guestName = guestName;
        this.guestPhone = guestPhone;
        this.guestEmail = guestEmail;
        this.admits = admits;
        this.issuedBy = issuedBy;
        this.code = newCode();
        this.token = newToken();
    }

    public Pass withFixedId(UUID id) {
        assignId(id);
        return this;
    }

    public void revoke(Instant at) {
        if (status != PassStatus.ISSUED) {
            throw new ApiException(ErrorCode.CONFLICT, "Only unused passes can be revoked (this one is " + status + ")");
        }
        status = PassStatus.REVOKED;
        revokedAt = at;
    }

    /** Demo seed only: a pass that was already scanned. */
    public void markCheckedInForSeed(Instant at) {
        status = PassStatus.CHECKED_IN;
        checkedInAt = at;
    }

    public String qrPayload() {
        return QR_PREFIX + token;
    }

    static String newCode() {
        char[] c = new char[8];
        for (int i = 0; i < 8; i++) {
            c[i] = CODE_ALPHABET.charAt(RANDOM.nextInt(CODE_ALPHABET.length()));
        }
        return new String(c);
    }

    static String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public UUID getEventId() {
        return eventId;
    }

    public UUID getGuestId() {
        return guestId;
    }

    public String getGuestName() {
        return guestName;
    }

    public String getGuestPhone() {
        return guestPhone;
    }

    public String getGuestEmail() {
        return guestEmail;
    }

    public int getAdmits() {
        return admits;
    }

    public String getCode() {
        return code;
    }

    public String getToken() {
        return token;
    }

    public PassStatus getStatus() {
        return status;
    }

    public Instant getCheckedInAt() {
        return checkedInAt;
    }

    public UUID getCheckedInBy() {
        return checkedInBy;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }
}
