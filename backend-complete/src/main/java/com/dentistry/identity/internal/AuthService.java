package com.dentistry.identity.internal;

import com.dentistry.shared.web.ApiException;
import java.time.Clock;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Logging in, staying logged in, and logging out. */
@Service
class AuthService {

    /** What the controller needs: the answer for the screen, and the refresh token for the cookie. */
    record Login(LoginResponse response, RefreshTokenService.Issued refreshToken) {}

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final TokenService accessTokens;
    private final RefreshTokenService refreshTokens;
    private final Clock clock;
    /** Checked against when the user doesn't exist, so both cases take the same time. */
    private final String dummyHash;

    AuthService(UserRepository users, PasswordEncoder encoder, TokenService accessTokens,
                RefreshTokenService refreshTokens, Clock clock) {
        this.users = users;
        this.encoder = encoder;
        this.accessTokens = accessTokens;
        this.refreshTokens = refreshTokens;
        this.clock = clock;
        this.dummyHash = encoder.encode("timing-equalizer");
    }

    /** Failed-login counters must be saved even though we answer with an error, hence noRollbackFor. */
    @Transactional(noRollbackFor = ApiException.class)
    Login login(LoginRequest req) {
        var found = users.findForLogin(User.normalizeUsername(req.username())).filter(User::isActive);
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
        return answer(user, refreshTokens.startLogin(user.getId()));
    }

    /**
     * A new access token, with the roles and permissions the user has now. noRollbackFor: when a stolen token is
     * detected we answer 401, and the deleted login must stay deleted.
     */
    @Transactional(noRollbackFor = ApiException.class)
    Login refresh(String refreshToken) {
        if (refreshToken == null) throw ApiException.notAuthenticated();
        User user = refreshTokens.ownerOf(refreshToken).flatMap(users::findForUpdate)
                .orElseThrow(ApiException::notAuthenticated);
        if (!user.isActive()) {
            refreshTokens.endAllLogins(user.getId());
            throw ApiException.notAuthenticated();
        }
        return answer(user, refreshTokens.rotate(user.getId(), refreshToken));
    }

    /** Ends this login. The access token itself can't be taken back, but it is over in 5 minutes at most. */
    @Transactional
    void logout(String refreshToken) {
        if (refreshToken == null) return;
        refreshTokens.ownerOf(refreshToken).flatMap(users::findForUpdate) // locked: waits for a refresh that is running
                .ifPresent(user -> refreshTokens.endLogin(refreshToken));
    }

    private Login answer(User user, RefreshTokenService.Issued refreshToken) {
        String accessToken = accessTokens.accessTokenFor(user, refreshToken.loginId());
        return new Login(new LoginResponse(MeResponse.from(user), accessToken, TokenService.LIFETIME.toSeconds()),
                refreshToken);
    }

    private static ApiException invalidCredentials() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "invalid_credentials", "Wrong username or password");
    }
}
