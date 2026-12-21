package com.dentistry;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

// Login is handled by identity's AuthService; no Spring Boot demo user with a generated password.
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class DentistryApplication {

	public static void main(String[] args) {
		SpringApplication.run(DentistryApplication.class, args);
	}

}
