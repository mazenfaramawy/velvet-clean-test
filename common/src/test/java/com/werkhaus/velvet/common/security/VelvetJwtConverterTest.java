package com.werkhaus.velvet.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;

/** Round-trips a real RS256 token: sign → verify → VelvetPrincipal. */
class VelvetJwtConverterTest {

    static NimbusJwtEncoder encoder;
    static JwtDecoder decoder;

    @BeforeAll
    static void keys() throws Exception {
        RSAKey key = new RSAKeyGenerator(2048).keyID("test").generate();
        encoder = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)));
        decoder = NimbusJwtDecoder.withPublicKey(key.toRSAPublicKey()).signatureAlgorithm(SignatureAlgorithm.RS256).build();
    }

    static Jwt token(JwtClaimsSet.Builder claims) {
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).keyId("test").build();
        String value = encoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
        return decoder.decode(value);
    }

    static JwtClaimsSet.Builder base(UUID user) {
        Instant now = Instant.now();
        return JwtClaimsSet.builder().issuer(VelvetClaims.ISSUER).subject(user.toString())
                .issuedAt(now).expiresAt(now.plusSeconds(900));
    }

    @Test
    void agentTokenCarriesOrganizationAndAssignedVenues() {
        UUID user = UUID.randomUUID(), org = UUID.randomUUID(), v1 = UUID.randomUUID(), v2 = UUID.randomUUID();
        Jwt jwt = token(base(user)
                .claim(VelvetClaims.ROLE, "AGENT")
                .claim(VelvetClaims.ORGANIZATION_ID, org.toString())
                .claim(VelvetClaims.VENUE_IDS, List.of(v1.toString())));

        VelvetAuthenticationToken auth = new VelvetJwtConverter().convert(jwt);
        VelvetPrincipal p = auth.getPrincipal();

        assertThat(p.userId()).isEqualTo(user);
        assertThat(p.organizationId()).contains(org);
        assertThat(p.isAgent()).isTrue();
        assertThat(p.canAccessVenue(v1)).isTrue();
        assertThat(p.canAccessVenue(v2)).isFalse();
        assertThat(auth.getAuthorities()).extracting("authority").containsExactly("ROLE_AGENT");
    }

    @Test
    void adminSeesEveryVenueOfTheirOrganization() {
        Jwt jwt = token(base(UUID.randomUUID())
                .claim(VelvetClaims.ROLE, "ADMIN")
                .claim(VelvetClaims.ORGANIZATION_ID, UUID.randomUUID().toString()));
        assertThat(VelvetJwtConverter.toPrincipal(jwt).canAccessVenue(UUID.randomUUID())).isTrue();
    }

    @Test
    void superAdminHasNoHomeOrganization() {
        Jwt jwt = token(base(UUID.randomUUID()).claim(VelvetClaims.ROLE, "SUPER_ADMIN"));
        VelvetPrincipal p = VelvetJwtConverter.toPrincipal(jwt);
        assertThat(p.isSuperAdmin()).isTrue();
        assertThat(p.organizationId()).isEmpty();
    }

    @Test
    void staffTokenWithoutOrganizationIsRejected() {
        Jwt jwt = token(base(UUID.randomUUID()).claim(VelvetClaims.ROLE, "ADMIN"));
        assertThatThrownBy(() -> VelvetJwtConverter.toPrincipal(jwt)).isInstanceOf(OAuth2AuthenticationException.class);
    }

    @Test
    void unknownRoleIsRejected() {
        Jwt jwt = token(base(UUID.randomUUID()).claim(VelvetClaims.ROLE, "GUEST")
                .claim(VelvetClaims.ORGANIZATION_ID, UUID.randomUUID().toString()));
        assertThatThrownBy(() -> VelvetJwtConverter.toPrincipal(jwt)).isInstanceOf(OAuth2AuthenticationException.class);
    }
}
