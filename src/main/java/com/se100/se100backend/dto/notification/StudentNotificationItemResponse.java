package com.se100.se100backend.dto.notification;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.se100.se100backend.enums.NotificationStatus;
import com.se100.se100backend.enums.NotificationType;
import lombok.Builder;
import lombok.Value;

import java.time.LocalDateTime;

@Value
@Builder
public class StudentNotificationItemResponse {
    Integer notificationId;
    Integer appointmentId;
    Integer requestId;
    NotificationType type;
    String title;
    String body;
    NotificationStatus status;
    @JsonProperty("isRead")
    boolean isRead;
    LocalDateTime createdAt;
    LocalDateTime readAt;
}
