package com.werkhaus.velvet.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.security.oauth2.resource.servlet.OAuth2ResourceServerAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Every servlet service validates the RS256 access token itself (defense in depth: the gateway
 * already did). Stateless, no sessions, no CSRF (bearer tokens only), method security on.
 * A service can replace any bean here (identity-service supplies its own {@link JwtDecoder}).
 */
@AutoConfiguration(before = {
        SecurityAutoConfiguration.class,
        OAuth2ResourceServerAutoConfiguration.class,
        UserDetailsServiceAutoConfiguration.class})
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnClass({SecurityFilterChain.class, JwtDecoder.class})
@EnableConfigurationProperties(VelvetSecurityProperties.class)
@EnableMethodSecurity
public class VelvetSecurityAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    CurrentUser currentUser() {
        return new CurrentUser();
    }

    @Bean(name = "venueAccess")
    @ConditionalOnMissingBean(name = "venueAccess")
    VenueAccess venueAccess(CurrentUser currentUser) {
        return new VenueAccess(currentUser);
    }

    @Bean
    @ConditionalOnMissingBean
    com.werkhaus.velvet.common.audit.AuditActor auditActor(CurrentUser currentUser, Clock clock) {
        return new com.werkhaus.velvet.common.audit.AuditActor(currentUser, clock);
    }

    @Bean
    @ConditionalOnMissingBean
    ApiErrorSecurityHandlers apiErrorSecurityHandlers(ObjectMapper objectMapper, Clock clock) {
        return new ApiErrorSecurityHandlers(objectMapper, clock);
    }

    @Bean
    @ConditionalOnMissingBean
    JwtDecoder jwtDecoder(VelvetSecurityProperties props) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(props.jwkSetUri())
                .jwsAlgorithm(SignatureAlgorithm.RS256)
                .build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(VelvetClaims.ISSUER)));
        return decoder;
    }

    @Bean
    @ConditionalOnMissingBean
    SecurityFilterChain velvetSecurityFilterChain(HttpSecurity http,
                                                  VelvetSecurityProperties props,
                                                  JwtDecoder jwtDecoder,
                                                  ApiErrorSecurityHandlers handlers) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(AbstractHttpConfigurer::disable) // CORS is handled once, at the gateway
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(props.allPublicPaths().toArray(String[]::new)).permitAll()
                        .requestMatchers("/internal/**").authenticated()
                        // service tokens are for service-to-service endpoints only
                        .anyRequest().access(ServiceTokenRestriction.staffOnly()))
                .oauth2ResourceServer(rs -> rs
                        .jwt(jwt -> jwt.decoder(jwtDecoder).jwtAuthenticationConverter(new VelvetJwtConverter()))
                        .authenticationEntryPoint(handlers.authenticationEntryPoint())
                        .accessDeniedHandler(handlers.accessDeniedHandler()))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(handlers.authenticationEntryPoint())
                        .accessDeniedHandler(handlers.accessDeniedHandler()));
        return http.build();
    }
}
