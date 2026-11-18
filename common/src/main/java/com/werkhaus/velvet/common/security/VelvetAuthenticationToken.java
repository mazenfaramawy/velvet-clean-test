package com.werkhaus.velvet.common.security;

import java.util.List;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

/** Authentication whose principal is a {@link VelvetPrincipal}; the raw JWT is kept as credentials. */
public class VelvetAuthenticationToken extends AbstractAuthenticationToken {

    private final VelvetPrincipal principal;
    private final Jwt jwt;

    public VelvetAuthenticationToken(VelvetPrincipal principal, Jwt jwt) {
        super(List.of(new SimpleGrantedAuthority(principal.role().authority())));
        this.principal = principal;
        this.jwt = jwt;
        setAuthenticated(true);
    }

    @Override
    public VelvetPrincipal getPrincipal() {
        return principal;
    }

    @Override
    public Jwt getCredentials() {
        return jwt;
    }

    @Override
    public String getName() {
        return principal.userId().toString();
    }
}
