package com.se100.se100backend.service.impl;


import com.se100.se100backend.config.TimeConfig;import com.se100.se100backend.dto.notification.StudentNotificationItemResponse;
import com.se100.se100backend.dto.notification.StudentNotificationsResponse;
import com.se100.se100backend.entity.Notification;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.NotificationType;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.NotificationRepository;
import com.se100.se100backend.service.StudentNotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class StudentNotificationServiceImpl implements StudentNotificationService {

    private static final List<NotificationType> STUDENT_INBOX_TYPES =
            List.of(NotificationType.APPOINTMENT, NotificationType.SUPPORT_REQUEST);

    private final NotificationRepository notificationRepository;

    @Override
    @Transactional(readOnly = true)
    public StudentNotificationsResponse listMyNotifications(User studentUser) {
        Integer userId = studentUser.getUserId();
        List<StudentNotificationItemResponse> items = notificationRepository
                .findTop20ByRecipientUserUserIdAndTypeInOrderByCreatedAtDescNotificationIdDesc(
                        userId, STUDENT_INBOX_TYPES)
                .stream()
                .map(StudentNotificationServiceImpl::toResponse)
                .toList();
        long unreadCount = notificationRepository.countByRecipientUserUserIdAndTypeInAndReadAtIsNull(
                userId, STUDENT_INBOX_TYPES);

        return StudentNotificationsResponse.builder()
                .unreadCount(unreadCount)
                .items(items)
                .build();
    }

    @Override
    @Transactional
    public StudentNotificationItemResponse markAsRead(User studentUser, Integer notificationId) {
        Notification notification = notificationRepository
                .findByNotificationIdAndRecipientUserUserIdAndTypeIn(
                        notificationId, studentUser.getUserId(), STUDENT_INBOX_TYPES)
                .orElseThrow(() -> new AppException(ErrorCode.NOTIFICATION_NOT_FOUND));

        if (notification.getReadAt() == null) {
            notification.setReadAt(LocalDateTime.now(TimeConfig.DEFAULT_ZONE));
            notification = notificationRepository.saveAndFlush(notification);
        }
        return toResponse(notification);
    }

    @Override
    @Transactional
    public void markAllAsRead(User studentUser) {
        notificationRepository.markAllAsReadByTypes(
                studentUser.getUserId(), STUDENT_INBOX_TYPES, LocalDateTime.now(TimeConfig.DEFAULT_ZONE));
    }

    private static StudentNotificationItemResponse toResponse(Notification n) {
        Integer appointmentId = n.getAppointment() != null ? n.getAppointment().getAppointmentId() : null;
        Integer requestId = n.getRequest() != null ? n.getRequest().getRequestId() : null;
        boolean isSupportReq = n.getType() == NotificationType.SUPPORT_REQUEST;
        return StudentNotificationItemResponse.builder()
                .notificationId(n.getNotificationId())
                .appointmentId(appointmentId)
                .requestId(requestId)
                .type(n.getType())
                .title(n.getTitle() != null ? n.getTitle()
                        : (isSupportReq ? "Cập nhật yêu cầu hỗ trợ" : "Cập nhật lịch hẹn tham vấn"))
                .body(n.getBody() != null ? n.getBody()
                        : (isSupportReq ? "Yêu cầu hỗ trợ của bạn vừa được cập nhật." : "Lịch hẹn tham vấn của bạn vừa được cập nhật."))
                .status(n.getStatus())
                .isRead(n.getReadAt() != null)
                .createdAt(n.getCreatedAt())
                .readAt(n.getReadAt())
                .build();
    }
}
