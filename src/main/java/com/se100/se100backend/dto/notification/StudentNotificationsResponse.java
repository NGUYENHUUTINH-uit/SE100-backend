package com.se100.se100backend.dto.notification;

import lombok.Builder;
import lombok.Value;

import java.util.List;

@Value
@Builder
public class StudentNotificationsResponse {
    long unreadCount;
    List<StudentNotificationItemResponse> items;
}
