package com.werkhaus.velvet.identity.service;

import com.werkhaus.velvet.common.audit.AuditActor;
import com.werkhaus.velvet.common.audit.Audited;
import com.werkhaus.velvet.common.audit.AuditedResult;
import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.identity.domain.InviteCode;
import com.werkhaus.velvet.identity.repository.InviteCodeRepository;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Invite codes an ADMIN hands to new agents. A code only lets someone ask to join; approval is separate. */
@Service
public class InviteCodeService {

    /** Crockford-style: no I, L, O, U, 0 or 1, so codes can be read aloud or typed from a phone. */
    static final char[] ALPHABET = "23456789ABCDEFGHJKMNPQRSTVWXYZ".toCharArray();
    static final int LENGTH = 10;

    private final InviteCodeRepository codes;
    private final AuditActor actor;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public InviteCodeService(InviteCodeRepository codes, AuditActor actor, Clock clock) {
        this.codes = codes;
        this.actor = actor;
        this.clock = clock;
    }

    @Audited
    @Transactional
    public AuditedResult<InviteCode> create(UUID organizationId, String label, Integer maxUses, Integer expiresInDays) {
        Instant expiresAt = expiresInDays == null ? null : clock.instant().plus(Duration.ofDays(expiresInDays));
        String code;
        do {
            code = generate();
        } while (codes.existsByCode(code));
        InviteCode invite = codes.save(new InviteCode(organizationId, code, label, maxUses, expiresAt, actor.userId()));
        return AuditedResult.of(invite,
                actor.event(organizationId, "InviteCode", invite.getId(), null, "ACTIVE", label));
    }

    @Transactional(readOnly = true)
    public List<InviteCode> list(UUID organizationId) {
        return codes.findByOrganizationIdOrderByCreatedAtDesc(organizationId);
    }

    @Audited
    @Transactional
    public AuditedResult<InviteCode> revoke(UUID organizationId, UUID id) {
        InviteCode invite = codes.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> ApiException.notFound("Invite code", id));
        invite.revoke(clock.instant());
        return AuditedResult.of(invite, actor.event(organizationId, "InviteCode", id, "ACTIVE", "REVOKED", null));
    }

    String generate() {
        char[] out = new char[LENGTH];
        for (int i = 0; i < LENGTH; i++) {
            out[i] = ALPHABET[random.nextInt(ALPHABET.length)];
        }
        return new String(out);
    }
}
