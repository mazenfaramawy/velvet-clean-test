package com.werkhaus.velvet.common.web;

import com.werkhaus.velvet.common.security.CurrentUser;
import feign.RequestInterceptor;
import feign.RequestTemplate;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Forwards the correlation ID, the caller's bearer token and (for SUPER_ADMIN) the chosen
 * organization on every Feign call, so the downstream service sees the same user, applies the
 * same tenant scoping, and logs carry one trace ID across services.
 */
public class FeignPropagationInterceptor implements RequestInterceptor {

    @Override
    public void apply(RequestTemplate template) {
        String correlationId = MDC.get(CorrelationId.MDC_KEY);
        if (correlationId != null && !template.headers().containsKey(CorrelationId.HEADER)) {
            template.header(CorrelationId.HEADER, correlationId);
        }
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            copy(attrs, template, HttpHeaders.AUTHORIZATION);
            copy(attrs, template, CurrentUser.ORGANIZATION_HEADER);
        }
    }

    private static void copy(ServletRequestAttributes attrs, RequestTemplate template, String header) {
        String value = attrs.getRequest().getHeader(header);
        if (value != null && !template.headers().containsKey(header)) {
            template.header(header, value);
        }
    }
}
