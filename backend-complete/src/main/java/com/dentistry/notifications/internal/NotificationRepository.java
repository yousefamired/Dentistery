package com.dentistry.notifications.internal;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface NotificationRepository extends JpaRepository<Notification, Long> {

    List<Notification> findByUserIdOrderByIdDesc(long userId, Limit limit);

    long countByUserIdAndReadAtIsNull(long userId);

    Optional<Notification> findByIdAndUserId(long id, long userId);

    @Modifying
    @Query("update Notification n set n.readAt = :now where n.userId = :userId and n.id <= :upTo and n.readAt is null")
    void markReadUpTo(long userId, long upTo, Instant now);
}
