
package com.se100.se100backend.service.impl;

import com.se100.se100backend.entity.*;
import com.se100.se100backend.enums.*;
import com.se100.se100backend.repository.*;
import com.se100.se100backend.service.DeviceTokenService;
import com.se100.se100backend.service.EmergencyAlertDispatchService;
import com.se100.se100backend.service.FcmPushService;
import com.se100.se100backend.service.SharingPermissionService;
import com.se100.se100backend.service.SystemLogService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
public class EmergencyAlertDispatchServiceImpl implements EmergencyAlertDispatchService {

    private static final String TARGET_ALERTS = "Emergency_Alerts";
    private static final int ALERT_TTL_MINUTES = 15;
    private static final long STUDENT_UPDATE_TTL_MILLIS = 10 * 60 * 1000L;
    private static final String STUDENT_UPDATE_TITLE = "Cập nhật yêu cầu khẩn cấp";
    private static final String STUDENT_UPDATE_BODY = "Trạng thái hỗ trợ từ người liên hệ của bạn vừa được cập nhật. Mở ứng dụng để xem chi tiết.";

    private final SupportRequestRepository supportRequestRepository;
    private final StudentConsentRepository studentConsentRepository;
    private final EmergencyContactRepository emergencyContactRepository;
    private final EmergencyAlertRepository emergencyAlertRepository;
    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final SharingPermissionService sharingPermissionService;
    private final DeviceTokenService deviceTokenService;
    private final FcmPushService fcmPushService;
    private final SystemLogService systemLogService;
    private final TransactionTemplate txTemplate;

    public EmergencyAlertDispatchServiceImpl(
            SupportRequestRepository supportRequestRepository,
            StudentConsentRepository studentConsentRepository,
            EmergencyContactRepository emergencyContactRepository,
            EmergencyAlertRepository emergencyAlertRepository,
            NotificationRepository notificationRepository,
            UserRepository userRepository,
            SharingPermissionService sharingPermissionService,
            DeviceTokenService deviceTokenService,
            FcmPushService fcmPushService,
            SystemLogService systemLogService,
            PlatformTransactionManager transactionManager
    ) {
        this.supportRequestRepository = supportRequestRepository;
        this.studentConsentRepository = studentConsentRepository;
        this.emergencyContactRepository = emergencyContactRepository;
        this.emergencyAlertRepository = emergencyAlertRepository;
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.sharingPermissionService = sharingPermissionService;
        this.deviceTokenService = deviceTokenService;
        this.fcmPushService = fcmPushService;
        this.systemLogService = systemLogService;
        this.txTemplate = new TransactionTemplate(transactionManager);
        this.txTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    private record PreparedAlert(Integer alertId, Integer contactUserId, List<String> tokens) {}

    @Override
    @Async
    public void dispatchForSosAsync(Integer requestId, Integer studentId) {
        try {
            // Giao dịch 1: Kiểm tra consent, người liên hệ đủ điều kiện, tạo bản ghi PENDING và lấy token
            List<PreparedAlert> preparedAlerts = txTemplate.execute(status -> prepareAlerts(requestId, studentId));
            if (preparedAlerts == null || preparedAlerts.isEmpty()) {
                return;
            }

            // Ngoài giao dịch DB: Gọi FCM HTTP v1 (không giữ connection DB)
            for (PreparedAlert prepared : preparedAlerts) {
                sendAndRecordOutcome(requestId, prepared);
            }
        } catch (Exception ex) {
            log.warn("[SOS Dispatch] Lỗi khi xử lý gửi cảnh báo cho requestId={}: {}", requestId, ex.getMessage());
        }
    }

    @Override
    @Async
    public void notifyStudentOnContactResponseAsync(Integer alertId, Integer requestId, Integer studentUserId) {
        try {
            List<String> tokens = txTemplate.execute(status ->
                    deviceTokenService.findByUserId(studentUserId).stream()
                            .map(DeviceToken::getFcmToken)
                            .toList()
            );
            if (tokens == null || tokens.isEmpty()) {
                return;
            }

            FcmPushService.PushPayload payload = new FcmPushService.PushPayload(
                    STUDENT_UPDATE_TITLE,
                    STUDENT_UPDATE_BODY,
                    java.util.Map.of("type", "SOS_STATUS_UPDATE", "requestId", String.valueOf(requestId)),
                    FcmPushServiceImpl.CHANNEL_ID,
                    STUDENT_UPDATE_TTL_MILLIS,
                    true
            );

            boolean anySent = false;
            String lastError = null;
            List<String> invalidTokens = new ArrayList<>();
            for (String token : tokens) {
                FcmPushService.PushResult res = fcmPushService.sendNotification(token, payload);
                switch (res.status()) {
                    case SENT -> anySent = true;
                    case INVALID_TOKEN -> {
                        invalidTokens.add(token);
                        lastError = res.errorCode();
                    }
                    case NOT_CONFIGURED, FAILED -> lastError = res.errorCode();
                }
            }

            final boolean finalSent = anySent;
            final String finalError = lastError;
            txTemplate.executeWithoutResult(status -> {
                for (String invalid : invalidTokens) {
                    deviceTokenService.deleteInvalidToken(invalid);
                    systemLogService.log(null, "FCM_TOKEN_PRUNED", "Device_Tokens", studentUserId,
                            LogResult.SUCCESS, "Gỡ token không hợp lệ của sinh viên do FCM báo lỗi");
                }
                User studentUser = userRepository.getReferenceById(studentUserId);
                SupportRequest req = supportRequestRepository.getReferenceById(requestId);
                EmergencyAlert alert = emergencyAlertRepository.getReferenceById(alertId);
                LocalDateTime now = LocalDateTime.now();
                notificationRepository.save(Notification.builder()
                        .recipientUser(studentUser)
                        .request(req)
                        .alert(alert)
                        .type(NotificationType.CONTACT_ALERT)
                        .status(finalSent ? NotificationStatus.SENT : NotificationStatus.FAILED)
                        .errorCode(finalSent ? null : (finalError != null ? finalError : "FCM_FAILED"))
                        .sentAt(finalSent ? now : null)
                        .build());
            });
        } catch (Exception ex) {
            log.warn("[SOS Dispatch] Lỗi khi thông báo phản hồi người liên hệ tới studentUserId={}: {}",
                    studentUserId, ex.getMessage());
        }
    }

    private List<PreparedAlert> prepareAlerts(Integer requestId, Integer studentId) {
        SupportRequest supportRequest = supportRequestRepository.findById(requestId).orElse(null);
        if (supportRequest == null || supportRequest.getDeletedAt() != null) {
            return List.of();
        }

        // Chỉ chặn khi bản ghi GẦN NHẤT của ALERT_CONDITIONS là REVOKED
        Optional<StudentConsent> latestAlertConsent = studentConsentRepository
                .findByStudentStudentIdOrderByConsentedAtDescConsentIdDesc(studentId)
                .stream()
                .filter(c -> c.getScopeType() == ConsentScope.ALERT_CONDITIONS)
                .findFirst();

        if (latestAlertConsent.isPresent() && latestAlertConsent.get().getAction() == ConsentAction.REVOKED) {
            systemLogService.log(
                    supportRequest.getCreatedBy(),
                    "SOS_ALERT_BLOCKED_CONSENT",
                    "Support_Requests",
                    requestId,
                    LogResult.DENIED,
                    "Sinh viên đã thu hồi đồng ý ALERT_CONDITIONS"
            );
            return List.of();
        }

        List<EmergencyContact> eligibleContacts = emergencyContactRepository.findActiveByStudentId(studentId).stream()
                .filter(sharingPermissionService::canReceiveAlerts)
                .toList();

        if (eligibleContacts.isEmpty()) {
            systemLogService.log(
                    supportRequest.getCreatedBy(),
                    "SOS_ALERT_NO_ELIGIBLE_CONTACT",
                    "Support_Requests",
                    requestId,
                    LogResult.DENIED,
                    "Không có người liên hệ nào đủ điều kiện nhận cảnh báo"
            );
            return List.of();
        }

        LocalDateTime now = LocalDateTime.now();
        User alertCreator = resolveAlertCreator(supportRequest);
        List<PreparedAlert> result = new ArrayList<>();

        for (EmergencyContact contact : eligibleContacts) {
            Optional<EmergencyAlert> existing = emergencyAlertRepository
                    .findByRequestRequestIdAndContactContactIdAndDeletedAtIsNull(requestId, contact.getContactId());
            if (existing.isPresent()) {
                continue;
            }

            try {
                EmergencyAlert alert = EmergencyAlert.builder()
                        .request(supportRequest)
                        .recipientType(RecipientType.CONTACT)
                        .contact(contact)
                        .sharingBasis(SharingBasis.CONSENT)
                        .deliveryStatus(DeliveryStatus.PENDING)
                        .expiresAt(now.plusMinutes(ALERT_TTL_MINUTES))
                        .createdBy(alertCreator)
                        .build();
                EmergencyAlert saved = emergencyAlertRepository.saveAndFlush(alert);

                List<String> tokens = deviceTokenService.findByUserId(contact.getUser().getUserId())
                        .stream()
                        .map(DeviceToken::getFcmToken)
                        .toList();

                result.add(new PreparedAlert(saved.getAlertId(), contact.getUser().getUserId(), tokens));
            } catch (DataIntegrityViolationException ex) {
                log.info("[SOS Dispatch] Bỏ qua trùng lặp EmergencyAlert cho requestId={}, contactId={}",
                        requestId, contact.getContactId());
            }
        }
        return result;
    }

    private User resolveAlertCreator(SupportRequest supportRequest) {
        if (supportRequest.getAssignedTo() != null && supportRequest.getAssignedTo().getUser() != null) {
            return supportRequest.getAssignedTo().getUser();
        }
        User creator = supportRequest.getCreatedBy();
        if (creator != null && (creator.getRole() == UserRole.COUNSELOR || creator.getRole() == UserRole.ADMIN)) {
            return creator;
        }
        List<User> counselors = userRepository.findActiveByRoleAndStatus(UserRole.COUNSELOR, UserStatus.ACTIVE);
        if (counselors != null && !counselors.isEmpty()) {
            return counselors.get(0);
        }
        List<User> admins = userRepository.findActiveByRoleAndStatus(UserRole.ADMIN, UserStatus.ACTIVE);
        if (admins != null && !admins.isEmpty()) {
            return admins.get(0);
        }
        return creator;
    }

    private void sendAndRecordOutcome(Integer requestId, PreparedAlert prepared) {
        if (prepared.tokens().isEmpty()) {
            txTemplate.executeWithoutResult(status -> markFailed(
                    prepared.alertId(),
                    prepared.contactUserId(),
                    requestId,
                    "NO_DEVICE_TOKEN",
                    "Người liên hệ chưa có device token"
            ));
            return;
        }

        boolean anySent = false;
        String lastErrorCode = null;
        List<String> invalidTokens = new ArrayList<>();

        for (String token : prepared.tokens()) {
            FcmPushService.PushResult pushResult = fcmPushService.sendSosAlert(token, prepared.alertId());
            switch (pushResult.status()) {
                case SENT -> anySent = true;
                case INVALID_TOKEN -> {
                    invalidTokens.add(token);
                    lastErrorCode = pushResult.errorCode();
                }
                case NOT_CONFIGURED, FAILED -> lastErrorCode = pushResult.errorCode();
            }
        }

        final boolean finalSent = anySent;
        final String finalErrorCode = lastErrorCode;
        txTemplate.executeWithoutResult(status -> {
            for (String invalid : invalidTokens) {
                deviceTokenService.deleteInvalidToken(invalid);
                systemLogService.log(
                        null,
                        "FCM_TOKEN_PRUNED",
                        "Device_Tokens",
                        prepared.contactUserId(),
                        LogResult.SUCCESS,
                        "Gỡ token không hợp lệ do FCM báo lỗi"
                );
            }

            if (finalSent) {
                markDelivered(prepared.alertId(), prepared.contactUserId(), requestId);
            } else {
                markFailed(
                        prepared.alertId(),
                        prepared.contactUserId(),
                        requestId,
                        finalErrorCode != null ? finalErrorCode : "FCM_FAILED",
                        "Gửi FCM thất bại"
                );
            }
        });
    }

    private void markDelivered(Integer alertId, Integer recipientUserId, Integer requestId) {
        EmergencyAlert alert = emergencyAlertRepository.findById(alertId).orElse(null);
        if (alert == null) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        alert.setDeliveryStatus(DeliveryStatus.DELIVERED);
        alert.setSentAt(now);
        emergencyAlertRepository.save(alert);

        notificationRepository.save(Notification.builder()
                .recipientUser(alert.getContact().getUser())
                .request(alert.getRequest())
                .alert(alert)
                .type(NotificationType.CONTACT_ALERT)
                .status(NotificationStatus.SENT)
                .sentAt(now)
                .build());

        systemLogService.log(
                alert.getCreatedBy(),
                "SOS_FCM_SENT",
                TARGET_ALERTS,
                alertId,
                LogResult.SUCCESS,
                "requestId=" + requestId + ", recipientUserId=" + recipientUserId
        );
    }

    private void markFailed(Integer alertId, Integer recipientUserId, Integer requestId, String errorCode, String note) {
        EmergencyAlert alert = emergencyAlertRepository.findById(alertId).orElse(null);
        if (alert == null) {
            return;
        }
        alert.setDeliveryStatus(DeliveryStatus.FAILED);
        emergencyAlertRepository.save(alert);

        notificationRepository.save(Notification.builder()
                .recipientUser(alert.getContact().getUser())
                .request(alert.getRequest())
                .alert(alert)
                .type(NotificationType.CONTACT_ALERT)
                .status(NotificationStatus.FAILED)
                .errorCode(errorCode)
                .sentAt(LocalDateTime.now())
                .build());

        systemLogService.log(
                alert.getCreatedBy(),
                "SOS_FCM_FAILED",
                TARGET_ALERTS,
                alertId,
                LogResult.DENIED,
                "requestId=" + requestId + ", recipientUserId=" + recipientUserId + ", code=" + errorCode + " | " + note
        );
    }
}
