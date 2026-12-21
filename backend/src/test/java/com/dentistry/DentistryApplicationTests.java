package com.dentistry;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.userdetails.UserDetailsService;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class DentistryApplicationTests {

    @Autowired ApplicationContext context;

    @Test
    void contextLoads() {
    }

    /** Login is our own (AuthService); Spring Boot's demo in-memory user must not exist. */
    @Test
    void noDemoUserStore() {
        assertThat(context.getBeanNamesForType(UserDetailsService.class)).isEmpty();
    }
}
