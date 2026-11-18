package com.werkhaus.velvet.common.security;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code velvet.security.*}
 *
 * @param jwkSetUri   where identity-service publishes its RS256 public key(s)
 * @param publicPaths extra Ant-style paths a service exposes without a token
 */
@ConfigurationProperties("velvet.security")
public record VelvetSecurityProperties(String jwkSetUri, List<String> publicPaths) {

    public VelvetSecurityProperties {
        jwkSetUri = jwkSetUri == null ? "http://identity-service:8081/.well-known/jwks.json" : jwkSetUri;
        publicPaths = publicPaths == null ? List.of() : List.copyOf(publicPaths);
    }

    /** Paths open on every service: health probes, API docs, and the public guest API. */
    public List<String> allPublicPaths() {
        List<String> paths = new ArrayList<>(List.of(
                "/actuator/health", "/actuator/health/**", "/actuator/info",
                "/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**",
                "/api/public/**", "/error"));
        paths.addAll(publicPaths);
        return paths;
    }
}
