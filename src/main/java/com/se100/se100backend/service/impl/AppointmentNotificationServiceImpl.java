package com.se100.se100backend.service.impl;


import com.se100.se100backend.config.TimeConfig;import com.se100.se100backend.entity.Appointment;
import com.se100.se100backend.entity.DeviceToken;
import com.se100.se100backend.entity.Notification;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.NotificationStatus;
import com.se100.se100backend.enums.NotificationType;
import com.se100.se100backend.event.AppointmentStatusChangedEvent;
import com.se100.se100backend.repository.AppointmentRepository;
import com.se100.se100backend.repository.NotificationRepository;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.service.AppointmentNotificationService;
import com.se100.se100backend.service.DeviceTokenService;
import com.se100.se100backend.service.FcmPushService;
import com.se100.se100backend.service.SystemLogService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class AppointmentNotificationServiceImpl implements AppointmentNotificationService {

    public static final String APPOINTMENT_CHANNEL_ID = "appointment_updates";
    public static final String TYPE_APPOINTMENT_STATUS_UPDATE = "APPOINTMENT_STATUS_UPDATE";
    static final long APPOINTMENT_TTL_MILLIS = TimeUnit.HOURS.toMillis(24);
    private static final DateTimeFormatter TIME_DATE_FMT = DateTimeFormatter.ofPattern("HH:mm 'ngày' dd/MM/yyyy");

    private final DeviceTokenService deviceTokenService;
    private final FcmPushService fcmPushService;
    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final AppointmentRepository appointmentRepository;
    private final SystemLogService systemLogService;
    private final TransactionTemplate txTemplate;

    public AppointmentNotificationServiceImpl(
            DeviceTokenService deviceTokenService,
            FcmPushService fcmPushService,
            NotificationRepository notificationRepository,
            UserRepository userRepository,
            AppointmentRepository appointmentRepository,
            SystemLogService systemLogService,
            PlatformTransactionManager transactionManager
    ) {
        this.deviceTokenService = deviceTokenService;
        this.fcmPushService = fcmPushService;
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.appointmentRepository = appointmentRepository;
        this.systemLogService = systemLogService;
        this.txTemplate = new TransactionTemplate(transactionManager);
        this.txTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    private record NotificationCopy(String title, String body) {}

    @Override
    @Async
    public void notifyStudentOnStatusChangeAsync(AppointmentStatusChangedEvent event) {
        if (event == null || event.getAppointmentId() == null
                || event.getStudentUserId() == null || event.getAction() == null) {
            return;
        }
        try {
            NotificationCopy copy = buildCopy(event.getAction(), event.getStartTime());
            List<String> tokens = txTemplate.execute(status ->
                    deviceTokenService.findByUserId(event.getStudentUserId()).stream()
                            .map(DeviceToken::getFcmToken)
                            .toList()
            );

            boolean anySent = false;
            String lastError = null;
            List<String> invalidTokens = new ArrayList<>();

            if (tokens == null || tokens.isEmpty()) {
                lastError = "NO_DEVICE_TOKEN";
            } else {
                FcmPushService.PushPayload payload = new FcmPushService.PushPayload(
                        copy.title(),
                        copy.body(),
                        Map.of(
                                "type", TYPE_APPOINTMENT_STATUS_UPDATE,
                                "appointmentId", String.valueOf(event.getAppointmentId()),
                                "status", event.getAction().name()
                        ),
                        APPOINTMENT_CHANNEL_ID,
                        APPOINTMENT_TTL_MILLIS,
                        true
                );

                for (String token : tokens) {
                    FcmPushService.PushResult result = fcmPushService.sendNotification(token, payload);
                    switch (result.status()) {
                        case SENT -> anySent = true;
                        case INVALID_TOKEN -> {
                            invalidTokens.add(token);
                            lastError = result.errorCode();
                        }
                        case NOT_CONFIGURED, FAILED -> lastError = result.errorCode();
                    }
                }
            }

            final boolean finalSent = anySent;
            final String finalError = finalSent ? null : (lastError != null ? lastError : "FCM_FAILED");
            txTemplate.executeWithoutResult(status -> {
                for (String invalid : invalidTokens) {
                    deviceTokenService.deleteInvalidToken(invalid);
                    systemLogService.log(null, "FCM_TOKEN_PRUNED", "Device_Tokens",
                            event.getStudentUserId(), LogResult.SUCCESS,
                            "Gỡ token không hợp lệ của sinh viên do FCM báo lỗi");
                }

                User studentUser = userRepository.getReferenceById(event.getStudentUserId());
                Appointment appointment = appointmentRepository.getReferenceById(event.getAppointmentId());
                LocalDateTime now = LocalDateTime.now(TimeConfig.DEFAULT_ZONE);

                notificationRepository.save(Notification.builder()
                        .recipientUser(studentUser)
                        .appointment(appointment)
                        .type(NotificationType.APPOINTMENT)
                        .title(copy.title())
                        .body(copy.body())
                        .status(finalSent ? NotificationStatus.SENT : NotificationStatus.FAILED)
                        .errorCode(finalError)
                        .sentAt(now)
                        .build());

                systemLogService.log(
                        null,
                        finalSent ? "APPOINTMENT_FCM_SENT" : "APPOINTMENT_FCM_FAILED",
                        "Appointments",
                        event.getAppointmentId(),
                        finalSent ? LogResult.SUCCESS : LogResult.DENIED,
                        "recipientUserId=" + event.getStudentUserId()
                                + ", action=" + event.getAction().name()
                                + (finalError != null ? ", code=" + finalError : "")
                );
            });
        } catch (Exception ex) {
            log.warn("[Appointment Notification] Lỗi khi gửi thông báo lịch hẹn appointmentId={}, studentUserId={}: {}",
                    event.getAppointmentId(), event.getStudentUserId(), ex.getMessage());
        }
    }

    static NotificationCopy buildCopy(AppointmentStatusChangedEvent.Action action, LocalDateTime startTime) {
        String timeSuffix = startTime != null ? " lúc " + startTime.format(TIME_DATE_FMT) : "";
        return switch (action) {
            case CONFIRMED -> new NotificationCopy(
                    "Lịch hẹn tham vấn đã được xác nhận",
                    "Lịch hẹn" + timeSuffix + " đã được chuyên viên xác nhận. Mở mục Lịch hẹn để xem chi tiết."
            );
            case KEPT -> new NotificationCopy(
                    "Chuyên viên giữ nguyên lịch hẹn",
                    "Lịch hẹn" + timeSuffix + " được giữ nguyên khung giờ cũ. Mở mục Lịch hẹn để xem chi tiết."
            );
            case REJECTED -> new NotificationCopy(
                    "Lịch hẹn tham vấn đã bị hủy",
                    "Lịch hẹn" + timeSuffix + " đã được chuyên viên hủy. Mở mục Lịch hẹn để xem lý do và đặt lại lịch."
            );
        };
    }
}
