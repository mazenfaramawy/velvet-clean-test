package com.werkhaus.velvet.venue;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * venue-service: Venues, areas, tables, weekday time slots, blackout dates, capacity and venue policies.
 */
@SpringBootApplication
public class VenueServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(VenueServiceApplication.class, args);
    }
}
