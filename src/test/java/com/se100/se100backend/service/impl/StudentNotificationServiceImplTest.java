package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.notification.StudentNotificationItemResponse;
import com.se100.se100backend.dto.notification.StudentNotificationsResponse;
import com.se100.se100backend.entity.Appointment;
import com.se100.se100backend.entity.Notification;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.NotificationStatus;
import com.se100.se100backend.enums.NotificationType;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.NotificationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StudentNotificationServiceImplTest {

    @Mock
    private NotificationRepository notificationRepository;

    private StudentNotificationServiceImpl service;
    private User studentUser;

    @BeforeEach
    void setUp() {
        service = new StudentNotificationServiceImpl(notificationRepository);
        studentUser = User.builder().userId(201).username("21522648").role(UserRole.STUDENT).status(UserStatus.ACTIVE).build();
    }

    @Test
    void listMyNotifications_returnsItemsAndUnreadCount() {
        Notification unread = Notification.builder()
                .notificationId(11)
                .recipientUser(studentUser)
                .appointment(Appointment.builder().appointmentId(88).build())
                .type(NotificationType.APPOINTMENT)
                .title("Lịch hẹn tham vấn đã được xác nhận")
                .body("Lịch hẹn lúc 09:00 ngày 10/12/2026 đã được xác nhận.")
                .status(NotificationStatus.SENT)
                .readAt(null)
                .build();
        Notification read = Notification.builder()
                .notificationId(10)
                .recipientUser(studentUser)
                .appointment(Appointment.builder().appointmentId(87).build())
                .type(NotificationType.APPOINTMENT)
                .title("Chuyên viên giữ nguyên lịch hẹn")
                .body("Lịch hẹn giữ nguyên.")
                .status(NotificationStatus.FAILED)
                .readAt(LocalDateTime.of(2026, 12, 3, 10, 0))
                .build();

        when(notificationRepository.findTop20ByRecipientUserUserIdAndTypeOrderByCreatedAtDescNotificationIdDesc(
                201, NotificationType.APPOINTMENT)).thenReturn(List.of(unread, read));
        when(notificationRepository.countByRecipientUserUserIdAndTypeAndReadAtIsNull(
                201, NotificationType.APPOINTMENT)).thenReturn(1L);

        StudentNotificationsResponse resp = service.listMyNotifications(studentUser);

        assertThat(resp.getUnreadCount()).isEqualTo(1L);
        assertThat(resp.getItems()).hasSize(2);
        assertThat(resp.getItems().get(0).isRead()).isFalse();
        assertThat(resp.getItems().get(0).getAppointmentId()).isEqualTo(88);
        assertThat(resp.getItems().get(1).isRead()).isTrue();
    }

    @Test
    void markAsRead_ownedNotification_updatesReadAt() {
        Notification unread = Notification.builder()
                .notificationId(11)
                .recipientUser(studentUser)
                .appointment(Appointment.builder().appointmentId(88).build())
                .type(NotificationType.APPOINTMENT)
                .title("Title")
                .body("Body")
                .status(NotificationStatus.SENT)
                .build();
        when(notificationRepository.findByNotificationIdAndRecipientUserUserIdAndType(
                11, 201, NotificationType.APPOINTMENT)).thenReturn(Optional.of(unread));
        when(notificationRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

        StudentNotificationItemResponse resp = service.markAsRead(studentUser, 11);

        assertThat(resp.isRead()).isTrue();
        assertThat(resp.getReadAt()).isNotNull();
    }

    @Test
    void markAsRead_notOwnedOrMissing_throwsNotificationNotFound() {
        when(notificationRepository.findByNotificationIdAndRecipientUserUserIdAndType(
                99, 201, NotificationType.APPOINTMENT)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.markAsRead(studentUser, 99))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.NOTIFICATION_NOT_FOUND);
    }

    @Test
    void markAllAsRead_delegatesToRepository() {
        service.markAllAsRead(studentUser);

        verify(notificationRepository).markAllAsRead(eq(201), eq(NotificationType.APPOINTMENT), any(LocalDateTime.class));
    }
}
