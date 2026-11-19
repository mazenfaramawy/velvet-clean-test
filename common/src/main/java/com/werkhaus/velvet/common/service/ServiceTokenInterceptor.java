package com.werkhaus.velvet.common.service;

import feign.RequestInterceptor;
import feign.RequestTemplate;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Inside {@link ServiceCallContext}, and only when the incoming request carries no staff token,
 * authenticate the Feign call with a service token for that organization.
 */
public class ServiceTokenInterceptor implements RequestInterceptor {

    private final ServiceTokens tokens;

    public ServiceTokenInterceptor(ServiceTokens tokens) {
        this.tokens = tokens;
    }

    @Override
    public void apply(RequestTemplate template) {
        UUID org = ServiceCallContext.currentOrganization();
        if (org == null || template.headers().containsKey(HttpHeaders.AUTHORIZATION) || callerHasToken()) {
            return;
        }
        template.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.forOrganization(org));
    }

    private static boolean callerHasToken() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs
                && attrs.getRequest().getHeader(HttpHeaders.AUTHORIZATION) != null;
    }
}
