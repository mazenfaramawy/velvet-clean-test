package com.werkhaus.velvet.common.web;

import com.werkhaus.velvet.common.error.GlobalExceptionHandler;
import com.werkhaus.velvet.common.error.SecurityExceptionHandler;
import java.time.Clock;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/** Servlet-side plumbing shared by every service: error format, correlation IDs, Feign propagation. */
@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class VelvetWebAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    GlobalExceptionHandler globalExceptionHandler(Clock clock) {
        return new GlobalExceptionHandler(clock);
    }

    @Bean
    FilterRegistrationBean<CorrelationIdFilter> correlationIdFilter() {
        FilterRegistrationBean<CorrelationIdFilter> reg = new FilterRegistrationBean<>(new CorrelationIdFilter());
        reg.setOrder(Ordered.HIGHEST_PRECEDENCE); // before security, so 401s are traceable too
        reg.addUrlPatterns("/*");
        return reg;
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "org.springframework.security.access.AccessDeniedException")
    static class SecurityErrors {
        @Bean
        @ConditionalOnMissingBean
        SecurityExceptionHandler securityExceptionHandler(Clock clock) {
            return new SecurityExceptionHandler(clock);
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "feign.RequestInterceptor")
    static class Feign {
        @Bean
        @ConditionalOnMissingBean
        FeignPropagationInterceptor feignPropagationInterceptor() {
            return new FeignPropagationInterceptor();
        }
    }
}
