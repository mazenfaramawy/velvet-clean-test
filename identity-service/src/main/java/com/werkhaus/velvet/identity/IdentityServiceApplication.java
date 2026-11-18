    package com.werkhaus.velvet.identity;

    import org.springframework.boot.SpringApplication;
    import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.scheduling.annotation.EnableScheduling;

    /**
     * identity-service: Organizations, staff users, roles, venue assignments, invite codes, sign-up + approval, login, RS256 JWT issuing.
     */
    @SpringBootApplication
@EnableFeignClients
@ConfigurationPropertiesScan
@EnableScheduling
    public class IdentityServiceApplication {

        public static void main(String[] args) {
            SpringApplication.run(IdentityServiceApplication.class, args);
        }
    }
