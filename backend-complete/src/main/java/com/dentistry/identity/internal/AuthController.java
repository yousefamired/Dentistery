package com.dentistry.identity.internal;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The access token goes to the screen in the answer, the refresh token goes to the browser in a cookie. */
@RestController
@RequestMapping("/api/auth")
class AuthController {

    private final AuthService auth;
    private final RefreshCookie cookie;

    AuthController(AuthService auth, RefreshCookie cookie) {
        this.auth = auth;
        this.cookie = cookie;
    }

    @PostMapping("/login")
    ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest req, HttpServletRequest request) {
        return answer(auth.login(req), request);
    }

    @PostMapping("/refresh")
    ResponseEntity<LoginResponse> refresh(
            @CookieValue(name = RefreshCookie.NAME, required = false) String refreshToken, HttpServletRequest request) {
        return answer(auth.refresh(refreshToken), request);
    }

    @PostMapping("/logout")
    ResponseEntity<Void> logout(
            @CookieValue(name = RefreshCookie.NAME, required = false) String refreshToken, HttpServletRequest request) {
        auth.logout(refreshToken);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookie.cleared(request).toString())
                .build();
    }

    private ResponseEntity<LoginResponse> answer(AuthService.Login login, HttpServletRequest request) {
        var token = login.refreshToken();
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.with(token.token(), token.expiresAt(), request).toString())
                .body(login.response());
    }
}
