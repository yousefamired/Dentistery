package com.dentistry;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.scheduling.annotation.EnableScheduling;

// Login is handled by identity's AuthService; no Spring Boot demo user with a generated password.
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@EnableScheduling // for BookingWatcher and MonthOpener
public class DentistryApplication {

    public static void main(String[] args) {
        SpringApplication.run(DentistryApplication.class, args);
    }
}
