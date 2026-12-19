package com.se100.se100backend.service.impl;

import com.se100.se100backend.config.TimeConfig;
import com.se100.se100backend.entity.DeviceToken;
import com.se100.se100backend.entity.Notification;
import com.se100.se100backend.entity.SupportRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.NotificationStatus;
import com.se100.se100backend.enums.NotificationType;
import com.se100.se100backend.event.SupportRequestUpdatedEvent;
import com.se100.se100backend.repository.NotificationRepository;
import com.se100.se100backend.repository.SupportRequestRepository;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.service.DeviceTokenService;
import com.se100.se100backend.service.FcmPushService;
import com.se100.se100backend.service.SupportRequestNotificationService;
import com.se100.se100backend.service.SystemLogService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class SupportRequestNotificationServiceImpl implements SupportRequestNotificationService {

    public static final String CHANNEL_ID = "appointment_updates";
    public static final String TYPE_SUPPORT_REQUEST_UPDATE = "SUPPORT_REQUEST_UPDATE";
    static final long TTL_MILLIS = TimeUnit.HOURS.toMillis(24);

    private final DeviceTokenService deviceTokenService;
    private final FcmPushService fcmPushService;
    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final SupportRequestRepository supportRequestRepository;
    private final SystemLogService systemLogService;
    private final TransactionTemplate txTemplate;

    public SupportRequestNotificationServiceImpl(
            DeviceTokenService deviceTokenService,
            FcmPushService fcmPushService,
            NotificationRepository notificationRepository,
            UserRepository userRepository,
            SupportRequestRepository supportRequestRepository,
            SystemLogService systemLogService,
            PlatformTransactionManager transactionManager
    ) {
        this.deviceTokenService = deviceTokenService;
        this.fcmPushService = fcmPushService;
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.supportRequestRepository = supportRequestRepository;
        this.systemLogService = systemLogService;
        this.txTemplate = new TransactionTemplate(transactionManager);
        this.txTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    private record NotificationCopy(String title, String body) {}

    @Override
    @Async
    public void notifyStudentOnUpdateAsync(SupportRequestUpdatedEvent event) {
        if (event == null || event.getRequestId() == null
                || event.getStudentUserId() == null || event.getAction() == null) {
            return;
        }
        try {
            NotificationCopy copy = buildCopy(event);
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
                                "type", TYPE_SUPPORT_REQUEST_UPDATE,
                                "requestId", String.valueOf(event.getRequestId()),
                                "status", event.getAction().name()
                        ),
                        CHANNEL_ID,
                        TTL_MILLIS,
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
                SupportRequest request = supportRequestRepository.getReferenceById(event.getRequestId());
                LocalDateTime now = LocalDateTime.now(TimeConfig.DEFAULT_ZONE);

                notificationRepository.save(Notification.builder()
                        .recipientUser(studentUser)
                        .request(request)
                        .type(NotificationType.SUPPORT_REQUEST)
                        .title(copy.title())
                        .body(copy.body())
                        .status(finalSent ? NotificationStatus.SENT : NotificationStatus.FAILED)
                        .errorCode(finalError)
                        .sentAt(now)
                        .build());

                systemLogService.log(
                        null,
                        finalSent ? "SUPPORT_REQUEST_FCM_SENT" : "SUPPORT_REQUEST_FCM_FAILED",
                        "SupportRequest",
                        event.getRequestId(),
                        finalSent ? LogResult.SUCCESS : LogResult.DENIED,
                        "recipientUserId=" + event.getStudentUserId()
                                + ", action=" + event.getAction().name()
                                + (finalError != null ? ", code=" + finalError : "")
                );
            });
        } catch (Exception ex) {
            log.warn("[SupportRequest Notification] Lỗi khi gửi thông báo requestId={}, studentUserId={}: {}",
                    event.getRequestId(), event.getStudentUserId(), ex.getMessage());
        }
    }

    static NotificationCopy buildCopy(SupportRequestUpdatedEvent event) {
        String code = event.getRequestCode() != null ? event.getRequestCode() : "";
        String counselor = (event.getCounselorName() != null && !event.getCounselorName().isBlank())
                ? event.getCounselorName().trim()
                : "Chuyên viên tâm lý";
        return switch (event.getAction()) {
            case ACKNOWLEDGED -> new NotificationCopy(
                    "Yêu cầu hỗ trợ đã được tiếp nhận",
                    counselor + " đã tiếp nhận yêu cầu " + code + " của bạn và sẽ sớm phản hồi."
            );
            case CLOSED -> new NotificationCopy(
                    "Yêu cầu hỗ trợ đã hoàn tất",
                    "Yêu cầu " + code + " đã được phản hồi và hoàn tất. Mở mục Yêu cầu đã gửi để xem nội dung phản hồi."
            );
            case SCHEDULED -> new NotificationCopy(
                    "Đã sắp xếp lịch hẹn từ yêu cầu hỗ trợ",
                    counselor + " đã sắp xếp lịch hẹn tham vấn cho yêu cầu " + code + ". Mở mục Lịch hẹn để xem chi tiết."
            );
        };
    }
}
