package com.werkhaus.velvet.common.web;

import feign.RequestInterceptor;
import feign.RequestTemplate;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Forwards the correlation ID and the caller's bearer token on every Feign call, so the
 * downstream service sees the same user (and applies the same tenant scoping) and logs carry
 * one trace ID across services.
 */
public class FeignPropagationInterceptor implements RequestInterceptor {

    @Override
    public void apply(RequestTemplate template) {
        String correlationId = MDC.get(CorrelationId.MDC_KEY);
        if (correlationId != null && !template.headers().containsKey(CorrelationId.HEADER)) {
            template.header(CorrelationId.HEADER, correlationId);
        }
        if (template.headers().containsKey(HttpHeaders.AUTHORIZATION)) {
            return;
        }
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            String auth = attrs.getRequest().getHeader(HttpHeaders.AUTHORIZATION);
            if (auth != null) {
                template.header(HttpHeaders.AUTHORIZATION, auth);
            }
        }
    }
}
