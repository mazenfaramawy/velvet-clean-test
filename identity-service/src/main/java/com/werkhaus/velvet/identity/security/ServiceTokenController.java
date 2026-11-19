package com.werkhaus.velvet.identity.security;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.identity.config.IdentityProperties;
import com.werkhaus.velvet.identity.domain.Organization;
import com.werkhaus.velvet.identity.repository.OrganizationRepository;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Client-credentials for Velvet's own services (never routed by the gateway). A service proves who
 * it is with its secret and receives a short-lived SERVICE token for one active organization.
 */
@Hidden
@RestController
public class ServiceTokenController {

    private static final Logger log = LoggerFactory.getLogger(ServiceTokenController.class);

    private final IdentityProperties props;
    private final TokenService tokens;
    private final OrganizationRepository organizations;

    public ServiceTokenController(IdentityProperties props, TokenService tokens, OrganizationRepository organizations) {
        this.props = props;
        this.tokens = tokens;
        this.organizations = organizations;
    }

    public record ServiceTokenRequest(@NotBlank String clientId, @NotBlank String clientSecret, @NotNull UUID organizationId) {
    }

    public record ServiceTokenResponse(String accessToken, Instant expiresAt) {
    }

    @PostMapping("/internal/service-tokens")
    public ServiceTokenResponse issue(@Valid @RequestBody ServiceTokenRequest body) {
        String expected = props.serviceClients().get(body.clientId());
        if (expected == null || expected.isBlank() || !constantTimeEquals(expected, body.clientSecret())) {
            log.atWarn().addKeyValue("clientId", body.clientId()).log("Rejected service token request");
            throw new ApiException(ErrorCode.UNAUTHORIZED, "Unknown service client");
        }
        organizations.findById(body.organizationId()).filter(Organization::isActive)
                .orElseThrow(() -> ApiException.notFound("Organization", body.organizationId()));
        var token = tokens.issueServiceToken(body.clientId(), body.organizationId());
        return new ServiceTokenResponse(token.value(), token.expiresAt());
    }

    private static boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }
}
