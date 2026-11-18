    package com.werkhaus.velvet.reservation;

    import org.springframework.boot.SpringApplication;
    import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

    /**
     * reservation-service: Requests, bookings, walk-ins, table assignment, status lifecycle, attendance, booking codes, audit log, dashboard.
     */
    @SpringBootApplication
@EnableFeignClients
    public class ReservationServiceApplication {

        public static void main(String[] args) {
            SpringApplication.run(ReservationServiceApplication.class, args);
        }
    }
