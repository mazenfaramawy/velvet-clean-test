package com.werkhaus.velvet.venue;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cloud.openfeign.EnableFeignClients;

/**
 * venue-service: Venues, areas, tables, weekday time slots, blackout dates, capacity and venue policies.
 */
@SpringBootApplication
@EnableFeignClients
@EnableCaching
public class VenueServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(VenueServiceApplication.class, args);
    }
}
