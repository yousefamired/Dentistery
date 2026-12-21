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
}
