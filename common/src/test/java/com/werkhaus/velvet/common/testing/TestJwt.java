package com.werkhaus.velvet.common.testing;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.werkhaus.velvet.common.security.VelvetClaims;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/**
 * Real RS256 tokens for service tests. {@code @Import(TestJwt.Config.class)} makes the service
 * trust the test key instead of fetching identity-service's JWKS.
 */
public final class TestJwt {

    private static final RSAKey KEY;
    private static final NimbusJwtEncoder ENCODER;

    static {
        try {
            KEY = new RSAKeyGenerator(2048).keyID("test-key").generate();
            ENCODER = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(KEY)));
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private TestJwt() {
    }

    public static String admin(UUID org) {
        return token(UUID.randomUUID(), "ADMIN", org, List.of());
    }

    public static String agent(UUID org, UUID... venues) {
        return token(UUID.randomUUID(), "AGENT", org, Arrays.asList(venues));
    }

    public static String superAdmin() {
        return token(UUID.randomUUID(), "SUPER_ADMIN", null, List.of());
    }

    public static String token(UUID user, String role, UUID org, List<UUID> venues) {
        Instant now = Instant.now();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(VelvetClaims.ISSUER).subject(user.toString())
                .issuedAt(now).expiresAt(now.plusSeconds(900))
                .claim(VelvetClaims.ROLE, role)
                .claim(VelvetClaims.NAME, role.toLowerCase() + " tester");
        if (org != null) {
            claims.claim(VelvetClaims.ORGANIZATION_ID, org.toString());
        }
        if ("AGENT".equals(role)) {
            claims.claim(VelvetClaims.VENUE_IDS, venues.stream().map(UUID::toString).toList());
        }
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).keyId(KEY.getKeyID()).build();
        return ENCODER.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
    }

    @TestConfiguration(proxyBeanMethods = false)
    public static class Config {
        @Bean
        @Primary
        JwtDecoder testJwtDecoder() throws Exception {
            NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(KEY.toRSAPublicKey())
                    .signatureAlgorithm(SignatureAlgorithm.RS256).build();
            decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(VelvetClaims.ISSUER));
            return decoder;
        }
    }
}
