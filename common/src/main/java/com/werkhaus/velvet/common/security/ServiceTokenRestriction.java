package com.werkhaus.velvet.common.security;

import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

/** Authenticated, and not a {@link Role#SERVICE} token (those only open /internal/**). */
final class ServiceTokenRestriction {

    private ServiceTokenRestriction() {
    }

    static AuthorizationManager<RequestAuthorizationContext> staffOnly() {
        return (authentication, context) -> {
            var auth = authentication.get();
            boolean ok = auth != null && auth.isAuthenticated()
                    && auth.getPrincipal() instanceof VelvetPrincipal p && !p.isService();
            return new AuthorizationDecision(ok);
        };
    }
}
