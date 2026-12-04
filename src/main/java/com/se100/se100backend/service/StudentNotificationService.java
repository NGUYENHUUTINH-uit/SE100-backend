package com.se100.se100backend.service;

import com.se100.se100backend.dto.notification.StudentNotificationItemResponse;
import com.se100.se100backend.dto.notification.StudentNotificationsResponse;
import com.se100.se100backend.entity.User;

public interface StudentNotificationService {

    StudentNotificationsResponse listMyNotifications(User studentUser);

    StudentNotificationItemResponse markAsRead(User studentUser, Integer notificationId);

    void markAllAsRead(User studentUser);
}
