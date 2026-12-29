package com.dentistry.identity.internal;

import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/**
 * The access token: a signed note that says who you are and what you may do. The server believes it without asking the
 * database, so it lives only 5 minutes. After that the app fetches a new one (see {@link RefreshTokenService}), and
 * the user is read from the database again.
 */
@Service
class TokenService implements Converter<Jwt, AbstractAuthenticationToken> {

    static final Duration LIFETIME = Duration.ofMinutes(5);

    private static final String USERNAME = "username";
    private static final String AUTHORITIES = "authorities";
    private static final String LOGIN = "login";

    private final JwtEncoder encoder;
    private final Clock clock;

    TokenService(JwtEncoder encoder, Clock clock) {
        this.encoder = encoder;
        this.clock = clock;
    }

    /** Writes the token. Anybody can read what is in it, but nobody can change it without breaking the signature. */
    String accessTokenFor(User user, UUID loginId) {
        var now = clock.instant();
        var claims = JwtClaimsSet.builder()
                .subject(user.getId().toString())
                .claim(USERNAME, user.getUsername())
                .claim(AUTHORITIES, Authorities.of(user).stream().map(GrantedAuthority::getAuthority).toList())
                .claim(LOGIN, loginId.toString())
                .issuedAt(now)
                .expiresAt(now.plus(LIFETIME))
                .build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    /** Reads the token of a request. Spring Security has already checked the signature and the end time. */
    @Override
    public AbstractAuthenticationToken convert(Jwt token) {
        var user = new AuthenticatedUser(Long.parseLong(token.getSubject()), token.getClaimAsString(USERNAME),
                UUID.fromString(token.getClaimAsString(LOGIN)));
        var authorities = AuthorityUtils.createAuthorityList(token.getClaimAsStringList(AUTHORITIES));
        return UsernamePasswordAuthenticationToken.authenticated(user, null, authorities);
    }
}
