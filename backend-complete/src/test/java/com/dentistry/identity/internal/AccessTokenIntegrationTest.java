package com.dentistry.identity.internal;

import static com.dentistry.TestRequests.xsrf;
import static org.assertj.core.api.Assertions.assertThat;

import com.dentistry.ApiTest;
import com.dentistry.identity.Permission;
import com.dentistry.identity.Role;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Every login gives a signed 5-minute access token, and every other request is judged by it. */
class AccessTokenIntegrationTest extends ApiTest {

    @Value("${dentistry.jwt.secret}") String secret;

    @Test
    void loginReturnsAccessTokenNextToTheUser() {
        person("ahmed", Role.DENTIST);

        var answer = login("ahmed", PASSWORD).ok();

        assertThat(answer.<String>at("$.accessToken")).isNotBlank();
        assertThat(answer.<Integer>at("$.expiresIn")).isEqualTo(300);
        assertThat(answer.<String>at("$.username")).isEqualTo("ahmed"); // the user's own fields, not one level deeper
    }

    /** Decoding with the configured secret also proves the token was signed with it (HS256). */
    @Test
    void tokenIdentifiesTheUserAndCarriesTheirAuthorities() {
        var sara = person("sara", Role.DENTIST, Permission.FINANCE_VIEW);

        Jwt token = decode(tokenOf(sara));

        assertThat(token.getSubject()).isEqualTo(String.valueOf(sara.id()));
        assertThat(token.getClaimAsString("username")).isEqualTo("sara");
        assertThat(token.getClaimAsStringList("authorities"))
                .containsExactlyInAnyOrder("ROLE_DENTIST", "FINANCE_VIEW");
    }

    /** Decision 1: permissions may be out of date for at most 5 minutes. */
    @Test
    void tokenExpiresFiveMinutesAfterItWasIssued() {
        Jwt token = decode(tokenOf(person("ahmed", Role.DENTIST)));

        assertThat(token.getIssuedAt()).isNotNull();
        assertThat(Duration.between(token.getIssuedAt(), token.getExpiresAt())).isEqualTo(Duration.ofMinutes(5));
    }

    @Test
    void theServerStopsAcceptingItAfterFiveMinutes() {
        String token = tokenOf(person("ahmed", Role.DENTIST));

        clock.forward(Duration.ofMinutes(5));
        assertThat(meWith(token)).isEqualTo(200);
        clock.forward(Duration.ofSeconds(1));
        assertThat(meWith(token)).isEqualTo(401);
    }

    /** Anybody can read a token and write a new one. Without the secret the signature is wrong. */
    @Test
    void aTokenSignedWithAnotherSecretIsRefused() {
        var ahmed = person("ahmed", Role.DENTIST);
        String[] real = tokenOf(ahmed).split("\\.");
        String payload = new String(Base64.getUrlDecoder().decode(real[1]), StandardCharsets.UTF_8);
        String promoted = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.replace("ROLE_DENTIST", "ROLE_ADMIN").getBytes(StandardCharsets.UTF_8));

        assertThat(meWith(real[0] + "." + promoted + "." + real[2])).isEqualTo(401);
        assertThat(meWith("not-a-token")).isEqualTo(401);
        // The old trick: a token that says "I have no signature".
        String none = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"alg\":\"none\"}".getBytes());
        assertThat(meWith(none + "." + promoted + ".")).isEqualTo(401);
    }

    /** The app always sends its old token along with whatever it does. That must not stop a new login. */
    @Test
    void aBadTokenDoesNotStopALogin() throws Exception {
        person("ahmed", Role.DENTIST);
        var request = MockMvcRequestBuilders.request(HttpMethod.POST, "/api/auth/login")
                .with(xsrf()).header("Authorization", "Bearer expired")
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("username", "ahmed", "password", PASSWORD)));

        assertThat(mvc.perform(request).andReturn().getResponse().getStatus()).isEqualTo(200);
    }

    private int meWith(String token) {
        var request = MockMvcRequestBuilders.get("/api/me").header("Authorization", "Bearer " + token);
        return send(null, request).status();
    }

    /** Checks the signature only: the tests' own clock stands in another year. */
    private Jwt decode(String token) {
        var key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        var decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(t -> OAuth2TokenValidatorResult.success());
        return decoder.decode(token);
    }
}
