package com.werkhaus.velvet.common.time;

import java.time.Clock;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * A single UTC {@link Clock}. All "now" logic takes it by injection so tests can pin time
 * (slot windows, booking window, the 15-minute no-show grace…).
 */
@AutoConfiguration
public class VelvetTimeAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    Clock clock() {
        return Clock.systemUTC();
    }
}
