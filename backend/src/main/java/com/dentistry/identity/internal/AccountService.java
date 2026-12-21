package com.dentistry.identity.internal;

import com.dentistry.identity.Language;
import com.dentistry.shared.web.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What a logged-in user can do to their own account. */
@Service
class AccountService {

    private final UserRepository users;
    private final PasswordEncoder encoder;

    AccountService(UserRepository users, PasswordEncoder encoder) {
        this.users = users;
        this.encoder = encoder;
    }

    @Transactional(readOnly = true)
    MeResponse me(long userId) {
        return MeResponse.from(load(userId));
    }

    @Transactional
    void changeLanguage(long userId, Language language) {
        load(userId).changeLanguage(language);
    }

    @Transactional
    void changePassword(long userId, String currentPassword, String newPassword) {
        User user = load(userId);
        if (!encoder.matches(currentPassword, user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "wrong_password", "Current password is wrong");
        }
        Passwords.requireStrong(newPassword);
        user.changePassword(encoder.encode(newPassword));
    }

    private User load(long userId) {
        return users.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "not_authenticated", "Not logged in"));
    }
}
