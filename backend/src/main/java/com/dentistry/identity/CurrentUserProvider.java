package com.dentistry.identity;

/** Public API of the identity module: gives other modules the logged-in user. */
public interface CurrentUserProvider {

    /** @throws com.dentistry.shared.web.ApiException 401 if nobody is logged in */
    CurrentUser current();
}
