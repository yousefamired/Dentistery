package com.dentistry.notifications.internal;

import java.time.Instant;
import java.util.Map;

record NotificationResponse(long id, NotificationType type, Map<String, String> params, Instant createdAt,
                            Instant readAt) {}
