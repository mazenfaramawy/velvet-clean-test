package com.werkhaus.velvet.reservation.support;

import com.werkhaus.velvet.common.security.CurrentUser;
import java.time.Clock;
import java.time.Instant;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

@TestConfiguration(proxyBeanMethods = false)
public class ReservationTestConfig {

    /** Wednesday 18 Nov 2026, 14:00 in Cairo. */
    public static final Instant START = Instant.parse("2026-11-18T12:00:00Z");

    @Bean
    @Primary
    MutableClock testClock() {
        return new MutableClock(START);
    }

    @Bean
    @Primary
    FakeVenues fakeVenues(CurrentUser currentUser, Clock clock) {
        return new FakeVenues(currentUser, clock);
    }

    @Bean
    @Primary
    FakeGuests fakeGuests(CurrentUser currentUser) {
        return new FakeGuests(currentUser);
    }
}
