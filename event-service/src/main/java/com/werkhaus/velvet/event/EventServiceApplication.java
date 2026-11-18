    package com.werkhaus.velvet.event;

    import org.springframework.boot.SpringApplication;
    import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

    /**
     * event-service: Events, passes and one-time QR check-in.
     */
    @SpringBootApplication
@EnableFeignClients
    public class EventServiceApplication {

        public static void main(String[] args) {
            SpringApplication.run(EventServiceApplication.class, args);
        }
    }
