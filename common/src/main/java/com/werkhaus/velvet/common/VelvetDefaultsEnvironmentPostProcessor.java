package com.werkhaus.velvet.common;

import java.io.IOException;
import java.io.UncheckedIOException;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.io.ClassPathResource;

/**
 * Adds {@code velvet-defaults.yml} as the <b>lowest-precedence</b> property source, so every
 * service shares one baseline (Eureka, actuator, JSON logs, Jackson) and any service's own
 * {@code application.yml} or environment variable overrides it.
 */
public class VelvetDefaultsEnvironmentPostProcessor implements EnvironmentPostProcessor {

    private static final String RESOURCE = "velvet-defaults.yml";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        ClassPathResource resource = new ClassPathResource(RESOURCE);
        if (!resource.exists()) {
            return;
        }
        try {
            new YamlPropertySourceLoader().load("velvetDefaults", resource)
                    .forEach(ps -> environment.getPropertySources().addLast(ps));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
