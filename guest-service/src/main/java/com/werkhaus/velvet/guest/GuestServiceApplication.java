    package com.werkhaus.velvet.guest;

    import org.springframework.boot.SpringApplication;
    import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

    /**
     * guest-service: Guest profiles (phone-identified, unique per organization), categories, tags, notes, visit/no-show counters, blacklist.
     */
    @SpringBootApplication
@EnableFeignClients
    public class GuestServiceApplication {

        public static void main(String[] args) {
            SpringApplication.run(GuestServiceApplication.class, args);
        }
    }
