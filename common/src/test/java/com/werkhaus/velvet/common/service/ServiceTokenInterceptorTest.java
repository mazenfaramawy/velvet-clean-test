package com.werkhaus.velvet.common.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import feign.RequestTemplate;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** Service tokens must reach the Feign call even when it runs on another (circuit-breaker) thread. */
class ServiceTokenInterceptorTest {

    final ServiceTokens tokens = mock(ServiceTokens.class);
    final ServiceTokenInterceptor interceptor = new ServiceTokenInterceptor(tokens);
    final UUID org = UUID.randomUUID();

    @AfterEach
    void clear() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void addsAServiceTokenInsideTheContext() {
        given(tokens.forOrganization(org)).willReturn("svc-token");
        RequestTemplate t = new RequestTemplate();
        ServiceCallContext.call(org, () -> {
            interceptor.apply(t);
            return null;
        });
        assertThat(t.headers().get("Authorization")).containsExactly("Bearer svc-token");
    }

    @Test
    void worksOnAnotherThreadThatOnlyReceivesTheRequestAttributes() {
        given(tokens.forOrganization(any())).willReturn("svc-token");
        ServletRequestAttributes attrs = new ServletRequestAttributes(new MockHttpServletRequest());
        RequestContextHolder.setRequestAttributes(attrs);
        RequestTemplate t = new RequestTemplate();
        ServiceCallContext.call(org, () -> CompletableFuture.runAsync(() -> {
            // what Spring Cloud OpenFeign's circuit breaker does on its worker thread:
            RequestContextHolder.setRequestAttributes(attrs);
            try {
                interceptor.apply(t);
            } finally {
                RequestContextHolder.resetRequestAttributes();
            }
        }).join());
        assertThat(t.headers().get("Authorization")).containsExactly("Bearer svc-token");
    }

    @Test
    void neverReplacesAStaffToken() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer staff");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        RequestTemplate t = new RequestTemplate();
        ServiceCallContext.call(org, () -> {
            interceptor.apply(t);
            return null;
        });
        assertThat(t.headers()).doesNotContainKey("Authorization");
    }

    @Test
    void outsideTheContextNothingIsAdded() {
        RequestTemplate t = new RequestTemplate();
        interceptor.apply(t);
        assertThat(t.headers()).doesNotContainKey("Authorization");
    }
}
