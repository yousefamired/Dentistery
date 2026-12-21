package com.dentistry;

import jakarta.servlet.http.Cookie;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Request helpers shared by all modules' web tests. */
public final class TestRequests {

    private static final String TOKEN = "test-xsrf-token";

    private TestRequests() {}

    /**
     * Sends CSRF protection exactly like the Angular app: the same value in the XSRF-TOKEN cookie and
     * the X-XSRF-TOKEN header. (Spring Security's own csrf() test helper is not used because it
     * replaces the cookie-based token storage with a session-based one for the rest of the test run.)
     */
    public static RequestPostProcessor xsrf() {
        return request -> {
            List<Cookie> cookies = new ArrayList<>();
            if (request.getCookies() != null) cookies.addAll(Arrays.asList(request.getCookies()));
            cookies.add(new Cookie("XSRF-TOKEN", TOKEN));
            request.setCookies(cookies.toArray(Cookie[]::new));
            request.addHeader("X-XSRF-TOKEN", TOKEN);
            return request;
        };
    }
}
