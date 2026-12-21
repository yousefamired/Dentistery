package com.dentistry.identity.internal;

import com.dentistry.shared.web.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Clock;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class AuthService {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final SecurityContextRepository contextRepository;
    private final Clock clock;
    /** Checked against when the user doesn't exist, so both cases take the same time. */
    private final String dummyHash;

    AuthService(UserRepository users, PasswordEncoder encoder, SecurityContextRepository contextRepository, Clock clock) {
        this.users = users;
        this.encoder = encoder;
        this.contextRepository = contextRepository;
        this.clock = clock;
        this.dummyHash = encoder.encode("timing-equalizer");
    }

    /** Failed-login counters must be saved even though we answer with an error, hence noRollbackFor. */
    @Transactional(noRollbackFor = ApiException.class)
    MeResponse login(LoginRequest req, HttpServletRequest request, HttpServletResponse response) {
        var found = users.findByUsername(User.normalizeUsername(req.username())).filter(User::isActive);
        if (found.isEmpty()) {
            encoder.matches(req.password(), dummyHash);
            throw invalidCredentials();
        }
        User user = found.get();
        var now = clock.instant();
        if (user.isLockedAt(now)) {
            throw new ApiException(HttpStatus.LOCKED, "account_locked", "Too many failed logins")
                    .with("lockedUntil", user.getLockedUntil());
        }
        if (!encoder.matches(req.password(), user.getPasswordHash())) {
            user.recordFailedLogin(now);
            throw invalidCredentials();
        }
        user.recordSuccessfulLogin();

        var principal = new AuthenticatedUser(user.getId(), user.getUsername());
        var authentication = UsernamePasswordAuthenticationToken.authenticated(principal, null, Authorities.of(user));
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        if (request.getSession(false) != null) {
            request.changeSessionId(); // never keep a session id that existed before login
        }
        contextRepository.saveContext(context, request, response);
        return MeResponse.from(user);
    }

    private static ApiException invalidCredentials() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "invalid_credentials", "Wrong username or password");
    }
}
