package com.dentistry.identity.internal;

import com.dentistry.identity.Language;
import com.dentistry.shared.web.ApiException;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What a logged-in user can do to their own account. */
@Service
class AccountService {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final RefreshTokenService logins;

    AccountService(UserRepository users, PasswordEncoder encoder, RefreshTokenService logins) {
        this.users = users;
        this.encoder = encoder;
        this.logins = logins;
    }

    @Transactional(readOnly = true)
    MeResponse me(long userId) {
        return MeResponse.from(users.findById(userId).orElseThrow(ApiException::notAuthenticated));
    }

    @Transactional
    void changeLanguage(long userId, Language language) {
        loadForChange(userId).changeLanguage(language);
    }

    /** Someone changing their password may suspect it was seen, so their other devices are logged out. */
    @Transactional
    void changePassword(long userId, String currentPassword, String newPassword, UUID thisLogin) {
        User user = loadForChange(userId);
        if (!encoder.matches(currentPassword, user.getPasswordHash())) {
            throw ApiException.badRequest("wrong_password", "Current password is wrong");
        }
        Passwords.requireStrong(newPassword);
        user.changePassword(encoder.encode(newPassword));
        logins.endOtherLogins(userId, thisLogin);
    }

    /** Locked. Otherwise a click here could write back old values over what the admin saves in the same moment. */
    private User loadForChange(long userId) {
        return users.findForUpdate(userId).orElseThrow(ApiException::notAuthenticated);
    }
}
