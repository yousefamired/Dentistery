package com.dentistry.identity.internal;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

/** The user's own fields (same as GET /api/me) with the access token next to them. {@code expiresIn} is in seconds. */
record LoginResponse(@JsonUnwrapped MeResponse me, String accessToken, long expiresIn) {}
