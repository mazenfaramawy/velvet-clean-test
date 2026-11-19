package com.werkhaus.velvet.common.service;

import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

/**
 * Marks a block of code as "calling other services on behalf of organization X with no staff
 * member involved". Inside it, Feign calls carry a service token for X instead of a user token.
 * <pre>{@code ServiceCallContext.call(orgId, () -> guests.findOrCreate(...))}</pre>
 * The organization is kept both in a thread-local and in the current request's attributes: Feign
 * may run the call on a circuit-breaker thread, and Spring Cloud OpenFeign copies request
 * attributes to that thread (it does not copy arbitrary thread-locals).
 */
public final class ServiceCallContext {

    static final String ATTRIBUTE = ServiceCallContext.class.getName() + ".organization";
    private static final ThreadLocal<UUID> ORGANIZATION = new ThreadLocal<>();

    private ServiceCallContext() {
    }

    public static <T> T call(UUID organizationId, Supplier<T> work) {
        UUID previous = ORGANIZATION.get();
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        Object previousAttr = attrs == null ? null : attrs.getAttribute(ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);
        ORGANIZATION.set(organizationId);
        if (attrs != null) {
            attrs.setAttribute(ATTRIBUTE, organizationId, RequestAttributes.SCOPE_REQUEST);
        }
        try {
            return work.get();
        } finally {
            if (previous == null) {
                ORGANIZATION.remove();
            } else {
                ORGANIZATION.set(previous);
            }
            if (attrs != null) {
                if (previousAttr == null) {
                    attrs.removeAttribute(ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);
                } else {
                    attrs.setAttribute(ATTRIBUTE, previousAttr, RequestAttributes.SCOPE_REQUEST);
                }
            }
        }
    }

    public static UUID currentOrganization() {
        UUID local = ORGANIZATION.get();
        if (local != null) {
            return local;
        }
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        return attrs == null ? null : (UUID) attrs.getAttribute(ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);
    }
}
