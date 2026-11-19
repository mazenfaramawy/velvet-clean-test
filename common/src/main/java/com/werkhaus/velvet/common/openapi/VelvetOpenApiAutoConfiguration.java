package com.werkhaus.velvet.common.openapi;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.HeaderParameter;
import io.swagger.v3.oas.models.servers.Server;
import org.springdoc.core.customizers.OpenApiCustomizer;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;

/**
 * OpenAPI metadata shared by every service. The server URL is relative ("/") so "Try it out" in
 * the gateway's aggregated Swagger UI always calls through the gateway, never a container address.
 */
@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnClass(name = "io.swagger.v3.oas.models.OpenAPI")
public class VelvetOpenApiAutoConfiguration {

    private static final String BEARER = "bearerAuth";

    @Bean
    @ConditionalOnMissingBean
    OpenAPI velvetOpenApi(@Value("${spring.application.name:velvet}") String service,
                          @Value("${spring.application.description:}") String description) {
        return new OpenAPI()
                .info(new Info()
                        .title("Velvet · " + service)
                        .description(description.isBlank() ? null : description)
                        .version("v1"))
                .servers(List.of(new Server().url("/").description("Through the API gateway")))
                .components(new Components().addSecuritySchemes(BEARER, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER));
    }

    /**
     * Staff endpoints get an optional X-Organization-Id field (used only by SUPER_ADMIN to choose
     * the organization); public endpoints are marked as needing no token.
     */
    @Bean
    OpenApiCustomizer velvetOperations() {
        return api -> {
            if (api.getPaths() == null) {
                return;
            }
            api.getPaths().forEach((path, item) -> item.readOperations().forEach(op -> {
                boolean open = path.startsWith("/api/public/") || path.startsWith("/.well-known/")
                        || path.equals("/api/auth/login") || path.equals("/api/auth/signup")
                        || path.equals("/api/auth/refresh") || path.equals("/api/auth/logout");
                if (open) {
                    op.setSecurity(java.util.List.of());
                } else if (path.startsWith("/api/")) {
                    op.addParametersItem(new HeaderParameter()
                            .name("X-Organization-Id")
                            .required(false)
                            .description("SUPER_ADMIN only: the organization to act in. Ignored for other roles.")
                            .schema(new StringSchema().format("uuid")));
                }
            }));
        };
    }
}
