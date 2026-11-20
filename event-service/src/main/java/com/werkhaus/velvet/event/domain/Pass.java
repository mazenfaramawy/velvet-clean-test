package com.werkhaus.velvet.event.domain;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

/**
 * Entry to one event. Passes from a public request admit one named person each (with a gender);
 * passes staff issue by hand may admit a group. The QR carries a 256-bit random token; the
 * 8-character code is the fallback typed at the door. People are admitted in one or more scans
 * (part of a group can arrive first) through a conditional UPDATE in {@code PassRepository}, so
 * simultaneous scans can never admit more people than the pass holds.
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

    /** Null for a friend who gave no phone number (no guest profile). */
    @Column(name = "guest_id", updatable = false)
    private UUID guestId;

    /** The public request this pass came from, if any. */
    @Column(name = "request_id", updatable = false)
    private UUID requestId;

    @Enumerated(EnumType.STRING)
    @Column(length = 8, updatable = false)
    private Gender gender;

    @Column(name = "ticket_type_id", updatable = false)
    private UUID ticketTypeId;

    /** What this ticket cost; 0 is free of charge (FOC). */
    @Column(nullable = false, precision = 10, scale = 2, updatable = false)
    private BigDecimal price = BigDecimal.ZERO;

    @Column(name = "guest_name", nullable = false, length = 120)
    private String guestName;

    @Column(name = "guest_phone", length = 16)
    private String guestPhone;

    @Column(name = "guest_email", length = 254)
    private String guestEmail;

    @Column(nullable = false)
    private int admits;

    /** How many of {@code admits} are inside, and how they split (passes from before v2 may not split). */
    @Column(nullable = false)
    private int admitted;

    @Column(name = "admitted_male", nullable = false)
    private int admittedMale;

    @Column(name = "admitted_female", nullable = false)
    private int admittedFemale;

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
        this.code = newCode0();
        this.token = newToken();
    }

    /** One person from an approved public request. */
    public static Pass forPerson(Event event, EventRequest request, UUID guestId, String name, String phone, String email,
                                 Gender gender, UUID issuedBy) {
        return forPerson(event, request, guestId, name, phone, email, gender, null, issuedBy);
    }

    public static Pass forPerson(Event event, EventRequest request, UUID guestId, String name, String phone, String email,
                                 Gender gender, TicketType ticket, UUID issuedBy) {
        Pass p = new Pass(event, guestId, name, phone, email, 1, issuedBy);
        p.requestId = request.getId();
        p.gender = gender;
        p.ticket(ticket);
        return p;
    }

    /** Staff-issued passes may carry a ticket type too (usually a free one). */
    public Pass ticket(TicketType ticket) {
        if (ticket != null) {
            this.ticketTypeId = ticket.getId();
            this.price = ticket.getPrice().multiply(BigDecimal.valueOf(admits));
        }
        return this;
    }

    /** A fresh code, after a collision with another pass's code. */
    public void regenerateCode() {
        this.code = newCode0();
    }

    public Pass withFixedId(UUID id) {
        assignId(id);
        return this;
    }

    public void revoke(Instant at) {
        if (status != PassStatus.ISSUED || admitted > 0) {
            throw new ApiException(ErrorCode.CONFLICT, admitted > 0
                    ? "Someone on this pass is already inside, so it can't be revoked"
                    : "Only unused passes can be revoked (this one is " + status + ")");
        }
        status = PassStatus.REVOKED;
        revokedAt = at;
    }

    /** Demo seed only: a pass that was already scanned. */
    public void markCheckedInForSeed(Instant at) {
        status = PassStatus.CHECKED_IN;
        checkedInAt = at;
        admitted = admits;
    }

    public int remaining() {
        return status == PassStatus.REVOKED ? 0 : admits - admitted;
    }

    public String qrPayload() {
        return QR_PREFIX + token;
    }

    public static String newCode() {
        return newCode0();
    }

    private static String newCode0() {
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

    public UUID getRequestId() {
        return requestId;
    }

    public Gender getGender() {
        return gender;
    }

    public UUID getTicketTypeId() {
        return ticketTypeId;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public int getAdmitted() {
        return admitted;
    }

    public int getAdmittedMale() {
        return admittedMale;
    }

    public int getAdmittedFemale() {
        return admittedFemale;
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
