package com.dentistry.identity.internal;

import static com.dentistry.TestRequests.xsrf;
import static com.dentistry.identity.internal.IdentityTestSupport.loginJson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dentistry.TestcontainersConfiguration;
import com.dentistry.identity.Permission;
import com.dentistry.identity.Role;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Set;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.web.servlet.MockMvc;

/** JWT step 1: a successful login also returns a signed 5-minute access token. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AccessTokenIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;
    @Value("${dentistry.jwt.secret}") String secret;
    IdentityTestSupport support;

    @BeforeEach
    void setUp() {
        support = new IdentityTestSupport(users, encoder, jdbc, mvc);
        support.clean();
    }

    @Test
    void loginReturnsAccessTokenNextToTheUser() throws Exception {
        support.createUser("ahmed", "correct-horse", Set.of(Role.DENTIST), Set.of());

        mvc.perform(post("/api/auth/login").with(xsrf())
                        .contentType(MediaType.APPLICATION_JSON).content(loginJson("ahmed", "correct-horse")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isString())
                .andExpect(jsonPath("$.expiresIn").value(300))
                // The user's fields stay where they were, so the current Angular app keeps working.
                .andExpect(jsonPath("$.username").value("ahmed"));
    }

    /** Decoding with the configured secret also proves the token was signed with it (HS256). */
    @Test
    void tokenIdentifiesTheUserAndCarriesTheirAuthorities() throws Exception {
        var sara = support.createUser("sara", "correct-horse", Set.of(Role.DENTIST), Set.of(Permission.FINANCE_VIEW));

        Jwt token = decode(loginAndGetToken("sara", "correct-horse"));

        assertThat(token.getSubject()).isEqualTo(String.valueOf(sara.getId()));
        assertThat(token.getClaimAsString("username")).isEqualTo("sara");
        assertThat(token.getClaimAsStringList("authorities"))
                .containsExactlyInAnyOrder("ROLE_DENTIST", "FINANCE_VIEW");
    }

    /** Decision 1: permissions may be out of date for at most 5 minutes. */
    @Test
    void tokenExpiresFiveMinutesAfterItWasIssued() throws Exception {
        support.createUser("ahmed", "correct-horse", Set.of(Role.DENTIST), Set.of());

        Jwt token = decode(loginAndGetToken("ahmed", "correct-horse"));

        assertThat(token.getIssuedAt()).isNotNull();
        assertThat(Duration.between(token.getIssuedAt(), token.getExpiresAt())).isEqualTo(Duration.ofMinutes(5));
    }

    private String loginAndGetToken(String username, String password) throws Exception {
        String body = mvc.perform(post("/api/auth/login").with(xsrf())
                        .contentType(MediaType.APPLICATION_JSON).content(loginJson(username, password)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.accessToken");
    }

    private Jwt decode(String token) {
        var key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        return NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build().decode(token);
    }
}
