package com.werkhaus.velvet.common.feign;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.werkhaus.velvet.common.web.FeignPropagationInterceptor;
import feign.Retryer;
import feign.codec.ErrorDecoder;
import java.time.Clock;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;

/**
 * Service-to-service defaults: propagate user + correlation, decode our error format, retry only
 * connection-level failures briefly (internal endpoints are idempotent), map outages to 503.
 * Timeouts and the circuit breaker are configured in velvet-defaults.yml.
 */
@AutoConfiguration
@ConditionalOnClass(name = "feign.RequestInterceptor")
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class VelvetFeignAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    FeignPropagationInterceptor feignPropagationInterceptor() {
        return new FeignPropagationInterceptor();
    }

    @Bean
    @ConditionalOnMissingBean
    ErrorDecoder apiErrorFeignDecoder(ObjectMapper objectMapper) {
        return new ApiErrorFeignDecoder(objectMapper);
    }

    /** 3 attempts within ~0.5 s for connect errors only; HTTP errors are never retried. */
    @Bean
    @ConditionalOnMissingBean
    Retryer feignRetryer() {
        return new Retryer.Default(100, 250, 3);
    }

    @Bean
    @ConditionalOnMissingBean
    FeignExceptionHandler feignExceptionHandler(Clock clock) {
        return new FeignExceptionHandler(clock);
    }
}
