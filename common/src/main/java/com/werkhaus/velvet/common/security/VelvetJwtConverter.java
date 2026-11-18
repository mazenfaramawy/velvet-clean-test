package com.werkhaus.velvet.common.security;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.jwt.Jwt;

/** Turns a signature-validated JWT into a {@link VelvetAuthenticationToken}. Malformed claims → 401. */
public class VelvetJwtConverter implements Converter<Jwt, VelvetAuthenticationToken> {

    @Override
    public VelvetAuthenticationToken convert(Jwt jwt) {
        return new VelvetAuthenticationToken(toPrincipal(jwt), jwt);
    }

    public static VelvetPrincipal toPrincipal(Jwt jwt) {
        try {
            Role role = Role.valueOf(jwt.getClaimAsString(VelvetClaims.ROLE));
            Optional<UUID> org = Optional.ofNullable(jwt.getClaimAsString(VelvetClaims.ORGANIZATION_ID))
                    .map(UUID::fromString);
            return new VelvetPrincipal(
                    UUID.fromString(jwt.getSubject()),
                    org,
                    role,
                    venueIds(jwt),
                    jwt.getClaimAsString(VelvetClaims.NAME),
                    jwt.getClaimAsString(VelvetClaims.EMAIL));
        } catch (RuntimeException e) {
            throw new OAuth2AuthenticationException(
                    new OAuth2Error(OAuth2ErrorCodes.INVALID_TOKEN, "Token claims are invalid", null), e);
        }
    }

    private static Set<UUID> venueIds(Jwt jwt) {
        Object raw = jwt.getClaims().get(VelvetClaims.VENUE_IDS);
        if (!(raw instanceof Collection<?> values)) {
            return Set.of();
        }
        Set<UUID> ids = new LinkedHashSet<>();
        values.forEach(v -> ids.add(UUID.fromString(String.valueOf(v))));
        return ids;
    }
}
