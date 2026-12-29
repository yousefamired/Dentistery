package com.dentistry.identity.internal;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/** The two halves of JWT: the encoder signs a token, the decoder checks one. Both use the same secret (HS256). */
@Configuration
class JwtConfig {

    /** Stops the app at startup when JWT_SECRET is missing or weak. */
    @Bean
    JwtSecret jwtSecret(@Value("${dentistry.jwt.secret:}") String raw) {
        return JwtSecret.of(raw);
    }

    @Bean
    JwtEncoder jwtEncoder(JwtSecret secret) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(secret.key()));
    }

    /** Checks the signature and the end time. Zero tolerance is fine, because the same computer signs and checks. */
    @Bean
    JwtDecoder jwtDecoder(JwtSecret secret, Clock clock) {
        var endTime = new JwtTimestampValidator(Duration.ZERO);
        endTime.setClock(clock);
        var decoder = NimbusJwtDecoder.withSecretKey(secret.key()).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(endTime);
        return decoder;
    }
}
