package com.dentistry.notifications.internal;

import com.dentistry.identity.CurrentUserProvider;
import com.dentistry.identity.Role;
import com.dentistry.identity.StaffMember;
import com.dentistry.identity.UserDirectory;
import com.dentistry.settings.ClinicClock;
import com.dentistry.shared.web.ApiException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class NotificationService {

    private final NotificationRepository notifications;
    private final UserDirectory users;
    private final CurrentUserProvider currentUser;
    private final ClinicClock clock;

    NotificationService(NotificationRepository notifications, UserDirectory users, CurrentUserProvider currentUser,
                        ClinicClock clock) {
        this.notifications = notifications;
        this.users = users;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    /** One message for each of these people. */
    @Transactional
    void tell(Collection<Long> userIds, NotificationType type, Map<String, String> params) {
        var now = clock.instant();
        notifications.saveAll(userIds.stream().map(id -> new Notification(id, type, params, now)).toList());
    }

    /** Everybody who works here now with one of these roles. Somebody with two of them gets one message. */
    @Transactional
    void tellRoles(Set<Role> roles, NotificationType type, Map<String, String> params) {
        tell(users.active().stream().filter(m -> roles.stream().anyMatch(m::hasRole)).map(StaffMember::id).toList(),
                type, params);
    }

    /** Newest first. */
    @Transactional(readOnly = true)
    List<NotificationResponse> mine() {
        return notifications.findByUserIdOrderByIdDesc(me(), Limit.of(100)).stream()
                .map(Notification::toResponse).toList();
    }

    @Transactional(readOnly = true)
    long unread() {
        return notifications.countByUserIdAndReadAtIsNull(me());
    }

    /** Somebody else's message answers 404, as if it didn't exist. */
    @Transactional
    void markRead(long id) {
        notifications.findByIdAndUserId(id, me()).orElseThrow(() -> ApiException.notFound("Notification"))
                .markRead(clock.instant());
    }

    @Transactional
    void markAllRead(long upTo) {
        notifications.markReadUpTo(me(), upTo, clock.instant());
    }

    private long me() {
        return currentUser.current().id();
    }
}
