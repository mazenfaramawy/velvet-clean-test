    package com.werkhaus.velvet.identity;

    import org.springframework.boot.SpringApplication;
    import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

    /**
     * identity-service: Organizations, staff users, roles, venue assignments, invite codes, sign-up + approval, login, RS256 JWT issuing.
     */
    @SpringBootApplication
@EnableFeignClients
    public class IdentityServiceApplication {

        public static void main(String[] args) {
            SpringApplication.run(IdentityServiceApplication.class, args);
        }
    }
