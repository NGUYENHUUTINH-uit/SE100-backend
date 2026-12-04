package com.se100.se100backend.service.impl;

import com.se100.se100backend.entity.Appointment;
import com.se100.se100backend.entity.DeviceToken;
import com.se100.se100backend.entity.Notification;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.DevicePlatform;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.NotificationStatus;
import com.se100.se100backend.enums.NotificationType;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.event.AppointmentStatusChangedEvent;
import com.se100.se100backend.repository.AppointmentRepository;
import com.se100.se100backend.repository.NotificationRepository;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.service.DeviceTokenService;
import com.se100.se100backend.service.FcmPushService;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AppointmentNotificationServiceImplTest {

    @Mock
    private DeviceTokenService deviceTokenService;
    @Mock
    private FcmPushService fcmPushService;
    @Mock
    private NotificationRepository notificationRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private AppointmentRepository appointmentRepository;
    @Mock
    private SystemLogService systemLogService;
    @Mock
    private PlatformTransactionManager transactionManager;

    private AppointmentNotificationServiceImpl service;
    private User studentUser;
    private Appointment appointment;

    @BeforeEach
    void setUp() {
        when(transactionManager.getTransaction(any())).thenReturn(mock(TransactionStatus.class));
        service = new AppointmentNotificationServiceImpl(
                deviceTokenService,
                fcmPushService,
                notificationRepository,
                userRepository,
                appointmentRepository,
                systemLogService,
                transactionManager
        );

        studentUser = User.builder().userId(201).username("21522648").role(UserRole.STUDENT).status(UserStatus.ACTIVE).build();
        appointment = Appointment.builder().appointmentId(88).build();
        when(userRepository.getReferenceById(201)).thenReturn(studentUser);
        when(appointmentRepository.getReferenceById(88)).thenReturn(appointment);
    }

    @Test
    void notifyStudent_confirmedWithValidToken_sendsFcmAndSavesSentNotification() {
        when(deviceTokenService.findByUserId(201)).thenReturn(List.of(
                DeviceToken.builder().fcmToken("token-1").platform(DevicePlatform.ANDROID).build()
        ));
        when(fcmPushService.sendNotification(eq("token-1"), any())).thenReturn(FcmPushService.PushResult.sent());

        LocalDateTime start = LocalDateTime.of(2026, 12, 10, 9, 0);
        service.notifyStudentOnStatusChangeAsync(new AppointmentStatusChangedEvent(
                88, 201, AppointmentStatusChangedEvent.Action.CONFIRMED, start));

        ArgumentCaptor<FcmPushService.PushPayload> payloadCaptor = ArgumentCaptor.forClass(FcmPushService.PushPayload.class);
        verify(fcmPushService).sendNotification(eq("token-1"), payloadCaptor.capture());
        FcmPushService.PushPayload payload = payloadCaptor.getValue();
        assertThat(payload.channelId()).isEqualTo(AppointmentNotificationServiceImpl.APPOINTMENT_CHANNEL_ID);
        assertThat(payload.data()).containsEntry("type", AppointmentNotificationServiceImpl.TYPE_APPOINTMENT_STATUS_UPDATE);
        assertThat(payload.data()).containsEntry("appointmentId", "88");
        assertThat(payload.data()).containsEntry("status", "CONFIRMED");
        assertThat(payload.title()).contains("xác nhận");
        assertThat(payload.body()).contains("09:00 ngày 10/12/2026");

        ArgumentCaptor<Notification> notifCaptor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(notifCaptor.capture());
        Notification saved = notifCaptor.getValue();
        assertThat(saved.getType()).isEqualTo(NotificationType.APPOINTMENT);
        assertThat(saved.getStatus()).isEqualTo(NotificationStatus.SENT);
        assertThat(saved.getErrorCode()).isNull();
        assertThat(saved.getSentAt()).isNotNull();
        assertThat(saved.getAppointment()).isSameAs(appointment);
        assertThat(saved.getTitle()).isEqualTo(payload.title());
        assertThat(saved.getBody()).isEqualTo(payload.body());

        verify(systemLogService).log(isNull(), eq("APPOINTMENT_FCM_SENT"), eq("Appointments"),
                eq(88), eq(LogResult.SUCCESS), contains("CONFIRMED"));
    }

    @Test
    void notifyStudent_noDeviceToken_stillSavesFailedNotificationForInAppInbox() {
        when(deviceTokenService.findByUserId(201)).thenReturn(List.of());

        service.notifyStudentOnStatusChangeAsync(new AppointmentStatusChangedEvent(
                88, 201, AppointmentStatusChangedEvent.Action.REJECTED, LocalDateTime.of(2026, 12, 11, 14, 0)));

        verifyNoInteractions(fcmPushService);
        ArgumentCaptor<Notification> notifCaptor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(notifCaptor.capture());
        Notification saved = notifCaptor.getValue();
        assertThat(saved.getStatus()).isEqualTo(NotificationStatus.FAILED);
        assertThat(saved.getErrorCode()).isEqualTo("NO_DEVICE_TOKEN");
        assertThat(saved.getSentAt()).isNotNull();
        assertThat(saved.getTitle()).contains("hủy");
        assertThat(saved.getBody()).contains("14:00 ngày 11/12/2026");

        verify(systemLogService).log(isNull(), eq("APPOINTMENT_FCM_FAILED"), eq("Appointments"),
                eq(88), eq(LogResult.DENIED), contains("NO_DEVICE_TOKEN"));
    }

    @Test
    void notifyStudent_multiDeviceOneValidOneInvalid_prunesInvalidAndMarksSent() {
        when(deviceTokenService.findByUserId(201)).thenReturn(List.of(
                DeviceToken.builder().fcmToken("dead-token").platform(DevicePlatform.ANDROID).build(),
                DeviceToken.builder().fcmToken("live-token").platform(DevicePlatform.ANDROID).build()
        ));
        when(fcmPushService.sendNotification(eq("dead-token"), any()))
                .thenReturn(FcmPushService.PushResult.invalidToken("UNREGISTERED"));
        when(fcmPushService.sendNotification(eq("live-token"), any()))
                .thenReturn(FcmPushService.PushResult.sent());

        service.notifyStudentOnStatusChangeAsync(new AppointmentStatusChangedEvent(
                88, 201, AppointmentStatusChangedEvent.Action.KEPT, LocalDateTime.of(2026, 12, 12, 10, 0)));

        verify(deviceTokenService).deleteInvalidToken("dead-token");
        verify(deviceTokenService, never()).deleteInvalidToken("live-token");

        ArgumentCaptor<Notification> notifCaptor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(notifCaptor.capture());
        assertThat(notifCaptor.getValue().getStatus()).isEqualTo(NotificationStatus.SENT);
        assertThat(notifCaptor.getValue().getErrorCode()).isNull();
        assertThat(notifCaptor.getValue().getSentAt()).isNotNull();
        assertThat(notifCaptor.getValue().getTitle()).contains("giữ nguyên");
    }

    @Test
    void notifyStudent_firebaseNotConfigured_savesFailedWithSentAt() {
        when(deviceTokenService.findByUserId(201)).thenReturn(List.of(
                DeviceToken.builder().fcmToken("token-1").platform(DevicePlatform.ANDROID).build()
        ));
        when(fcmPushService.sendNotification(eq("token-1"), any()))
                .thenReturn(FcmPushService.PushResult.notConfigured("FIREBASE_NOT_CONFIGURED"));

        service.notifyStudentOnStatusChangeAsync(new AppointmentStatusChangedEvent(
                88, 201, AppointmentStatusChangedEvent.Action.CONFIRMED, LocalDateTime.of(2026, 12, 13, 8, 30)));

        ArgumentCaptor<Notification> notifCaptor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(notifCaptor.capture());
        assertThat(notifCaptor.getValue().getStatus()).isEqualTo(NotificationStatus.FAILED);
        assertThat(notifCaptor.getValue().getErrorCode()).isEqualTo("FIREBASE_NOT_CONFIGURED");
        assertThat(notifCaptor.getValue().getSentAt()).isNotNull();
    }
}
