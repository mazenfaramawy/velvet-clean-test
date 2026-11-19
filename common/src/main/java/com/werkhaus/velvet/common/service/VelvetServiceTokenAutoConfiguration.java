package com.werkhaus.velvet.common.service;

import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestClient;

/**
 * Enabled in services that act for guests (velvet.service-client.id set): service tokens from
 * identity-service, attached to Feign calls made inside {@link ServiceCallContext}.
 */
@AutoConfiguration
@ConditionalOnClass(name = "feign.RequestInterceptor")
@ConditionalOnProperty("velvet.service-client.id")
public class VelvetServiceTokenAutoConfiguration {

    @Bean
    @LoadBalanced
    RestClient.Builder serviceTokenRestClientBuilder() {
        return RestClient.builder();
    }

    @Bean
    @ConditionalOnMissingBean
    ServiceTokens serviceTokens(RestClient.Builder serviceTokenRestClientBuilder,
                                @Value("${velvet.service-client.id}") String clientId,
                                @Value("${velvet.service-client.secret}") String clientSecret,
                                @Value("${velvet.service-client.identity-url:http://identity-service}") String identityUrl,
                                Clock clock) {
        return new ServiceTokens(serviceTokenRestClientBuilder.baseUrl(identityUrl).build(), clientId, clientSecret, clock);
    }

    @Bean
    ServiceTokenInterceptor serviceTokenInterceptor(ServiceTokens tokens) {
        return new ServiceTokenInterceptor(tokens);
    }
}
