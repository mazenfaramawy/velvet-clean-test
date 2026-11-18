package com.werkhaus.velvet.identity.security;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.werkhaus.velvet.common.security.VelvetClaims;
import com.werkhaus.velvet.identity.config.IdentityProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/**
 * identity-service signs tokens, and validates them with its own public key (no HTTP call to
 * itself). This {@link JwtDecoder} replaces the JWKS-based one from {@code common}.
 */
@Configuration
public class IdentitySecurityConfig {

    @Bean
    RsaKeyStore rsaKeyStore(IdentityProperties props) {
        return RsaKeyStore.load(props.jwt());
    }

    @Bean
    JwtEncoder jwtEncoder(RsaKeyStore keys) {
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(keys.signingKey())));
    }

    @Bean
    JwtDecoder jwtDecoder(RsaKeyStore keys) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(keys.publicKey())
                .signatureAlgorithm(SignatureAlgorithm.RS256)
                .build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(VelvetClaims.ISSUER));
        return decoder;
    }

    /** BCrypt cost 12: ~250 ms per check, deliberately slow for attackers, fine for humans. */
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }
}
