package com.dentistry.notifications.internal;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** One message for one person: a type and its values, not a sentence, so everybody reads it in their own language. */
@Entity
@Table(name = "notification")
class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long userId;
    @Enumerated(EnumType.STRING)
    private NotificationType type;
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, String> params;
    private Instant createdAt;
    private Instant readAt;

    protected Notification() {} // for JPA

    Notification(long userId, NotificationType type, Map<String, String> params, Instant createdAt) {
        this.userId = userId;
        this.type = type;
        this.params = params;
        this.createdAt = createdAt;
    }

    void markRead(Instant now) {
        if (readAt == null) readAt = now;
    }

    NotificationResponse toResponse() {
        return new NotificationResponse(id, type, params, createdAt, readAt);
    }
}
