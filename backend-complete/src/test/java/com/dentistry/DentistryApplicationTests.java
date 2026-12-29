package com.dentistry;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.security.core.userdetails.UserDetailsService;

class DentistryApplicationTests extends ApiTest {

    @Autowired ApplicationContext context;

    /** Also proves that every table fits its entity: the app doesn't start when Hibernate finds a difference. */
    @Test
    void contextLoads() {
        assertThat(context).isNotNull();
    }

    /** Login is our own (AuthService); Spring Boot's demo in-memory user must not exist. */
    @Test
    void noDemoUserStore() {
        assertThat(context.getBeanNamesForType(UserDetailsService.class)).isEmpty();
    }
}
