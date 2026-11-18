package com.werkhaus.velvet.identity.service;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.identity.config.IdentityProperties;
import com.werkhaus.velvet.identity.domain.RefreshToken;
import com.werkhaus.velvet.identity.repository.RefreshTokenRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Opaque, rotating refresh tokens (256 random bits, stored as SHA-256).
 * Every refresh replaces the token. If a token that was already replaced shows up again, someone
 * copied it: the whole family is revoked and the user must sign in again.
 */
@Service
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);

    private final RefreshTokenRepository tokens;
    private final IdentityProperties props;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public RefreshTokenService(RefreshTokenRepository tokens, IdentityProperties props, Clock clock) {
        this.tokens = tokens;
        this.props = props;
        this.clock = clock;
    }

    /** A raw token (to hand to the client once) and its stored row. */
    public record Issued(String rawToken, RefreshToken token) {
    }

    @Transactional
    public Issued issueNewFamily(UUID userId) {
        return issue(userId, UUID.randomUUID());
    }

    /**
     * Validates and rotates. Returns the new token; the caller must check the user is still allowed in.
     * Runs in its own transaction so a detected reuse stays revoked even if the caller fails.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, noRollbackFor = ApiException.class)
    public Issued rotate(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new ApiException(ErrorCode.INVALID_REFRESH_TOKEN);
        }
        Instant now = clock.instant();
        RefreshToken current = tokens.findByHashForUpdate(hash(rawToken))
                .orElseThrow(() -> new ApiException(ErrorCode.INVALID_REFRESH_TOKEN));
        if (current.isRevoked()) {
            int revoked = tokens.revokeFamily(current.getFamilyId(), now);
            log.atWarn().addKeyValue("userId", current.getUserId()).addKeyValue("revoked", revoked)
                    .log("Refresh token reuse detected: session family revoked");
            throw new ApiException(ErrorCode.INVALID_REFRESH_TOKEN);
        }
        if (current.isExpiredAt(now)) {
            current.revoke(now);
            throw new ApiException(ErrorCode.INVALID_REFRESH_TOKEN);
        }
        Issued next = issue(current.getUserId(), current.getFamilyId());
        current.rotateTo(next.token(), now);
        return next;
    }

    @Transactional
    public void revoke(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        tokens.findByHashForUpdate(hash(rawToken)).ifPresent(t -> tokens.revokeFamily(t.getFamilyId(), clock.instant()));
    }

    /** Housekeeping: rows past expiry are useless; keep a day for forensics. */
    @Scheduled(cron = "0 17 3 * * *", zone = "UTC")
    @Transactional
    public void purgeExpired() {
        int deleted = tokens.deleteExpiredBefore(clock.instant().minusSeconds(86_400));
        if (deleted > 0) {
            log.info("Purged {} expired refresh tokens", deleted);
        }
    }

    private Issued issue(UUID userId, UUID familyId) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant now = clock.instant();
        RefreshToken token = tokens.save(new RefreshToken(userId, familyId, hash(raw), now,
                now.plus(props.jwt().refreshTokenTtl())));
        return new Issued(raw, token);
    }

    static String hash(String raw) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
