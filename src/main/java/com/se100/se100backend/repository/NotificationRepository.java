package com.se100.se100backend.repository;

import com.se100.se100backend.entity.Notification;
import com.se100.se100backend.enums.NotificationType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, Integer> {

    List<Notification> findTop20ByRecipientUserUserIdAndTypeOrderByCreatedAtDescNotificationIdDesc(
            Integer recipientUserId,
            NotificationType type
    );

    long countByRecipientUserUserIdAndTypeAndReadAtIsNull(Integer recipientUserId, NotificationType type);

    Optional<Notification> findByNotificationIdAndRecipientUserUserIdAndType(
            Integer notificationId,
            Integer recipientUserId,
            NotificationType type
    );

    @Modifying
    @Query("""
            UPDATE Notification n
            SET n.readAt = :readAt
            WHERE n.recipientUser.userId = :recipientUserId
              AND n.type = :type
              AND n.readAt IS NULL
            """)
    int markAllAsRead(
            @Param("recipientUserId") Integer recipientUserId,
            @Param("type") NotificationType type,
            @Param("readAt") LocalDateTime readAt
    );
}
