package com.dentistry.identity.internal;

import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.stereotype.Component;

/** Logs a user out everywhere by deleting all their sessions from the database. */
@Component
class SessionRevoker {

    private final FindByIndexNameSessionRepository<?> sessions;

    SessionRevoker(FindByIndexNameSessionRepository<?> sessions) {
        this.sessions = sessions;
    }

    void revokeAll(String username) {
        sessions.findByPrincipalName(username).keySet().forEach(sessions::deleteById);
    }

    /** Logs a user out on every other device, keeping the session they are using now. */
    void revokeAllExcept(String username, String keepSessionId) {
        sessions.findByPrincipalName(username).keySet().stream()
                .filter(id -> !id.equals(keepSessionId))
                .forEach(sessions::deleteById);
    }
}
