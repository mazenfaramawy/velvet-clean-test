package com.werkhaus.velvet.identity.security;

import com.werkhaus.velvet.common.security.Role;
import com.werkhaus.velvet.common.security.VelvetClaims;
import com.werkhaus.velvet.identity.config.IdentityProperties;
import com.werkhaus.velvet.identity.domain.StaffUser;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/**
 * Issues short-lived RS256 access tokens. Everything a service needs to authorize a request is in
 * the token (organization, role, assigned venues), so no service has to call identity per request.
 */
@Service
public class TokenService {

    private final JwtEncoder encoder;
    private final RsaKeyStore keys;
    private final IdentityProperties props;
    private final Clock clock;

    public TokenService(JwtEncoder encoder, RsaKeyStore keys, IdentityProperties props, Clock clock) {
        this.encoder = encoder;
        this.keys = keys;
        this.props = props;
        this.clock = clock;
    }

    public IssuedAccessToken issueAccessToken(StaffUser user) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(props.jwt().accessTokenTtl());
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(VelvetClaims.ISSUER)
                .subject(user.getId().toString())
                .id(UUID.randomUUID().toString())
                .issuedAt(now)
                .notBefore(now)
                .expiresAt(expiresAt)
                .claim(VelvetClaims.ROLE, user.getRole().name())
                .claim(VelvetClaims.NAME, user.getFullName())
                .claim(VelvetClaims.EMAIL, user.getEmail())
                .claim("ver", user.getTokenVersion());
        if (user.getOrganizationId() != null) {
            claims.claim(VelvetClaims.ORGANIZATION_ID, user.getOrganizationId().toString());
        }
        if (user.getRole() == Role.AGENT) {
            List<String> venues = user.venueIds().stream().map(UUID::toString).sorted().toList();
            claims.claim(VelvetClaims.VENUE_IDS, venues);
        }
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).keyId(keys.signingKey().getKeyID()).build();
        String value = encoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
        return new IssuedAccessToken(value, expiresAt, props.jwt().accessTokenTtl().toSeconds());
    }

    /** A 5-minute token letting a Velvet service act for one organization on /internal/** endpoints. */
    public IssuedAccessToken issueServiceToken(String clientId, UUID organizationId) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(java.time.Duration.ofMinutes(5));
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(VelvetClaims.ISSUER)
                .subject(UUID.nameUUIDFromBytes(("service:" + clientId).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString())
                .id(UUID.randomUUID().toString())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .claim(VelvetClaims.ROLE, Role.SERVICE.name())
                .claim(VelvetClaims.NAME, clientId)
                .claim(VelvetClaims.ORGANIZATION_ID, organizationId.toString())
                .build();
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).keyId(keys.signingKey().getKeyID()).build();
        return new IssuedAccessToken(encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue(),
                expiresAt, 300);
    }

    public record IssuedAccessToken(String value, Instant expiresAt, long expiresInSeconds) {
    }
}
