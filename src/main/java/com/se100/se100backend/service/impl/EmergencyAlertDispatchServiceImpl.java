
package com.se100.se100backend.service.impl;

import com.se100.se100backend.config.TimeConfig;
import com.se100.se100backend.entity.*;
import com.se100.se100backend.enums.*;
import com.se100.se100backend.repository.*;
import com.se100.se100backend.service.DeviceTokenService;
import com.se100.se100backend.service.EmailService;
import com.se100.se100backend.service.EmergencyAlertDispatchService;
import com.se100.se100backend.service.FcmPushService;
import com.se100.se100backend.service.SharingPermissionService;
import com.se100.se100backend.service.StaffPushService;
import com.se100.se100backend.service.SystemLogService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Slf4j
@Service
public class EmergencyAlertDispatchServiceImpl implements EmergencyAlertDispatchService {

    private static final String TARGET_ALERTS = "Emergency_Alerts";
    private static final int ALERT_TTL_MINUTES = 15;
    private static final long STUDENT_UPDATE_TTL_MILLIS = 10 * 60 * 1000L;
    private static final String STUDENT_UPDATE_TITLE = "Cập nhật yêu cầu khẩn cấp";
    private static final String STUDENT_UPDATE_BODY = "Trạng thái hỗ trợ từ người liên hệ của bạn vừa được cập nhật. Mở ứng dụng để xem chi tiết.";
    private static final String PRIORITY2_PARALLEL_REASON = "Gửi cảnh báo song song tới người liên hệ dự phòng khi sinh viên kích hoạt SOS";
    private static final List<RequestStatus> COUNSELOR_ACTIVE_SOS_STATUSES = List.of(
            RequestStatus.ACKNOWLEDGED,
            RequestStatus.IN_PROGRESS,
            RequestStatus.NEED_RECONTACT
    );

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
    private final DutyShiftRepository dutyShiftRepository;
    private final StaffPushService staffPushService;
    private final SystemConfigRepository systemConfigRepository;
    private final EmailService emailService;
    private final Clock clock;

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
        this(
                supportRequestRepository,
                studentConsentRepository,
                emergencyContactRepository,
                emergencyAlertRepository,
                notificationRepository,
                userRepository,
                sharingPermissionService,
                deviceTokenService,
                fcmPushService,
                systemLogService,
                transactionManager,
                null,
                null,
                null,
                null,
                Clock.system(TimeConfig.DEFAULT_ZONE)
        );
    }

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
            PlatformTransactionManager transactionManager,
            DutyShiftRepository dutyShiftRepository,
            StaffPushService staffPushService,
            Clock clock
    ) {
        this(
                supportRequestRepository,
                studentConsentRepository,
                emergencyContactRepository,
                emergencyAlertRepository,
                notificationRepository,
                userRepository,
                sharingPermissionService,
                deviceTokenService,
                fcmPushService,
                systemLogService,
                transactionManager,
                dutyShiftRepository,
                staffPushService,
                null,
                null,
                clock
        );
    }

    @Autowired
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
            PlatformTransactionManager transactionManager,
            DutyShiftRepository dutyShiftRepository,
            StaffPushService staffPushService,
            SystemConfigRepository systemConfigRepository,
            EmailService emailService,
            Clock clock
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
        this.dutyShiftRepository = dutyShiftRepository;
        this.staffPushService = staffPushService;
        this.systemConfigRepository = systemConfigRepository;
        this.emailService = emailService;
        this.clock = clock != null ? clock : Clock.system(TimeConfig.DEFAULT_ZONE);
        this.txTemplate = new TransactionTemplate(transactionManager);
        this.txTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    private record PreparedAlert(Integer alertId, Integer contactUserId, List<String> tokens) {}

    private record StaffPushBatch(StaffPushService.Kind kind, List<Integer> userIds) {}

    private record ContactSyncTarget(Integer alertId, Integer contactUserId, List<String> tokens) {}

    private Clock effectiveClock() {
        return clock != null ? clock : Clock.system(TimeConfig.DEFAULT_ZONE);
    }

    private NotifyMethod resolveNotifyMethod() {
        if (systemConfigRepository == null) {
            return NotifyMethod.PUSH;
        }
        return systemConfigRepository.findById(SystemConfigRepository.CONFIG_ID)
                .map(c -> c.getNotiMethod() != null ? c.getNotiMethod() : NotifyMethod.PUSH)
                .orElse(NotifyMethod.PUSH);
    }

    @Override
    @Async
    public void dispatchForSosAsync(Integer requestId, Integer studentId) {
        try {
            NotifyMethod notiMethod = txTemplate.execute(status -> resolveNotifyMethod());
            if (notiMethod == NotifyMethod.EMAIL) {
                log.info("[SOS Dispatch] Cấu hình NotiMethod=EMAIL; Emergency_Contacts không lưu email nên vẫn gửi FCM Push tới người liên hệ (fallback NEED_RECONTACT nếu lỗi)");
            }
            // Giao dịch 1: Kiểm tra consent, người liên hệ đủ điều kiện, tạo bản ghi PENDING và lấy token
            List<PreparedAlert> preparedAlerts = txTemplate.execute(status -> prepareAlerts(requestId, studentId));
            if (preparedAlerts == null || preparedAlerts.isEmpty()) {
                return;
            }

            // Ngoài giao dịch DB: Gọi FCM HTTP v1 (không giữ connection DB)
            boolean anyDelivered = false;
            boolean anyFailed = false;
            for (PreparedAlert prepared : preparedAlerts) {
                boolean delivered = sendAndRecordOutcome(requestId, prepared);
                if (delivered) {
                    anyDelivered = true;
                } else {
                    anyFailed = true;
                }
            }

            if (anyFailed && !anyDelivered) {
                txTemplate.executeWithoutResult(status -> markSosNeedRecontactIfAllFailed(requestId));
            }
        } catch (Exception ex) {
            log.warn("[SOS Dispatch] Lỗi khi xử lý gửi cảnh báo cho requestId={}: {}", requestId, ex.getMessage());
        }
    }

    @Override
    @Async
    public void notifyStaffOnNewSosAsync(Integer requestId) {
        if (dutyShiftRepository == null || staffPushService == null) {
            return;
        }
        try {
            List<StaffPushBatch> batches = txTemplate.execute(status -> prepareStaffNotificationBatches(requestId));
            if (batches == null || batches.isEmpty()) {
                return;
            }
            for (StaffPushBatch batch : batches) {
                if (!batch.userIds().isEmpty()) {
                    staffPushService.pushSosEscalation(batch.userIds(), batch.kind(), requestId);
                }
            }
        } catch (Exception ex) {
            log.warn("[SOS Staff Dispatch] Lỗi khi báo chuyên viên ở T0 cho requestId={}: {}", requestId, ex.getMessage());
        }
    }

    private record StudentUpdateContext(List<String> tokens, NotifyMethod notiMethod, String studentEmail) {}

    @Override
    @Async
    public void notifyStudentOnContactResponseAsync(Integer alertId, Integer requestId, Integer studentUserId) {
        try {
            StudentUpdateContext ctx = txTemplate.execute(status -> {
                List<String> tokens = deviceTokenService.findByUserId(studentUserId).stream()
                        .map(DeviceToken::getFcmToken)
                        .toList();
                NotifyMethod method = resolveNotifyMethod();
                String email = supportRequestRepository.findById(requestId)
                        .map(SupportRequest::getStudent)
                        .map(Student::getEmail)
                        .orElse(null);
                return new StudentUpdateContext(tokens, method, email);
            });
            if (ctx == null) {
                return;
            }
            List<String> tokens = ctx.tokens();
            boolean anySent = false;
            String lastError = null;
            List<String> invalidTokens = new ArrayList<>();

            if (tokens != null && !tokens.isEmpty()) {
                FcmPushService.PushPayload payload = new FcmPushService.PushPayload(
                        STUDENT_UPDATE_TITLE,
                        STUDENT_UPDATE_BODY,
                        Map.of("type", "SOS_STATUS_UPDATE", "requestId", String.valueOf(requestId)),
                        FcmPushServiceImpl.CHANNEL_ID,
                        STUDENT_UPDATE_TTL_MILLIS,
                        true
                );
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
            }

            if ((ctx.notiMethod() == NotifyMethod.EMAIL || !anySent)
                    && emailService != null
                    && ctx.studentEmail() != null
                    && !ctx.studentEmail().isBlank()) {
                emailService.sendEmergencyNotification(ctx.studentEmail(), STUDENT_UPDATE_TITLE, STUDENT_UPDATE_BODY);
            }

            if (tokens == null || tokens.isEmpty()) {
                return;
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
                LocalDateTime now = LocalDateTime.now(effectiveClock());
                notificationRepository.save(Notification.builder()
                        .recipientUser(studentUser)
                        .request(req)
                        .alert(alert)
                        .type(NotificationType.CONTACT_ALERT)
                        .status(finalSent ? NotificationStatus.SENT : NotificationStatus.FAILED)
                        .errorCode(finalSent ? null : (finalError != null ? finalError : "FCM_FAILED"))
                        .sentAt(now)
                        .build());
            });
        } catch (Exception ex) {
            log.warn("[SOS Dispatch] Lỗi khi thông báo phản hồi người liên hệ tới studentUserId={}: {}",
                    studentUserId, ex.getMessage());
        }
    }

    @Override
    @Async
    public void notifyContactsOnSosUpdateAsync(Integer requestId, String updateKind, String title, String body) {
        try {
            List<ContactSyncTarget> targets = txTemplate.execute(status -> {
                List<EmergencyAlert> deliveredAlerts = emergencyAlertRepository.findActiveContactAlertsWithUserByRequestId(requestId);
                if (deliveredAlerts == null || deliveredAlerts.isEmpty()) {
                    return List.of();
                }
                List<ContactSyncTarget> list = new ArrayList<>();
                for (EmergencyAlert alert : deliveredAlerts) {
                    if (alert.getDeliveryStatus() != DeliveryStatus.DELIVERED || alert.getContact() == null
                            || alert.getContact().getUser() == null || !alert.getContact().getUser().isActive()) {
                        continue;
                    }
                    Integer userId = alert.getContact().getUser().getUserId();
                    List<String> tokens = deviceTokenService.findByUserId(userId).stream()
                            .map(DeviceToken::getFcmToken)
                            .toList();
                    if (!tokens.isEmpty()) {
                        list.add(new ContactSyncTarget(alert.getAlertId(), userId, tokens));
                    }
                }
                return list;
            });
            if (targets == null || targets.isEmpty()) {
                return;
            }

            List<Map.Entry<Integer, String>> invalidTokens = new ArrayList<>();
            for (ContactSyncTarget target : targets) {
                FcmPushService.PushPayload payload = new FcmPushService.PushPayload(
                        title,
                        body,
                        Map.of(
                                "type", "CONTACT_ALERT_UPDATE",
                                "alertId", String.valueOf(target.alertId()),
                                "requestId", String.valueOf(requestId),
                                "updateKind", updateKind
                        ),
                        FcmPushServiceImpl.CHANNEL_ID,
                        STUDENT_UPDATE_TTL_MILLIS,
                        true
                );
                for (String token : target.tokens()) {
                    FcmPushService.PushResult res = fcmPushService.sendNotification(token, payload);
                    if (res.status() == FcmPushService.Status.INVALID_TOKEN) {
                        invalidTokens.add(Map.entry(target.contactUserId(), token));
                    }
                }
            }

            if (!invalidTokens.isEmpty()) {
                txTemplate.executeWithoutResult(status -> {
                    for (Map.Entry<Integer, String> invalid : invalidTokens) {
                        deviceTokenService.deleteInvalidToken(invalid.getValue());
                        systemLogService.log(null, "FCM_TOKEN_PRUNED", "Device_Tokens", invalid.getKey(),
                                LogResult.SUCCESS, "Gỡ token không hợp lệ của người liên hệ khi đồng bộ SOS");
                    }
                });
            }
        } catch (Exception ex) {
            log.warn("[SOS Dispatch] Lỗi khi đồng bộ trạng thái SOS tới người liên hệ requestId={}: {}",
                    requestId, ex.getMessage());
        }
    }

    private List<StaffPushBatch> prepareStaffNotificationBatches(Integer requestId) {
        SupportRequest req = supportRequestRepository.findById(requestId).orElse(null);
        if (req == null || req.getDeletedAt() != null || req.getStatus() != RequestStatus.PENDING) {
            return List.of();
        }
        LocalDateTime now = LocalDateTime.now(effectiveClock());
        DutyShift shift = req.getShift();
        if (shift == null) {
            List<DutyShift> covering = dutyShiftRepository.findCovering(now);
            if (covering != null && !covering.isEmpty()) {
                shift = covering.getFirst();
            }
        }

        // BR-15: ngoài giờ phục vụ và chưa xếp ca trực đêm -> không bắn push làm phiền, giữ trong hàng đợi
        if (Boolean.TRUE.equals(req.getIsOutOfHours()) && shift == null) {
            return List.of();
        }

        List<StaffPushBatch> batches = new ArrayList<>();
        if (shift != null) {
            User primaryUser = activeUserOf(shift.getPrimaryCounselor());
            User backupUser = activeUserOf(shift.getBackupCounselor());
            if (primaryUser != null) {
                long primaryLoad = supportRequestRepository.countActiveAssignedBySourcesAndStatuses(
                        shift.getPrimaryCounselor().getCounselorId(),
                        List.of(RequestSource.STUDENT_SOS, RequestSource.COUNSELOR_INITIATED),
                        COUNSELOR_ACTIVE_SOS_STATUSES
                );
                saveInternalStaffNotification(primaryUser, req, "Tín hiệu SOS khẩn cấp mới",
                        "Sinh viên vừa kích hoạt SOS " + req.getRequestCode() + ".", now);
                batches.add(new StaffPushBatch(StaffPushService.Kind.SOS_NEW_ASSIGNMENT, List.of(primaryUser.getUserId())));

                // Quá tải / surge: trực chính đang bận >= 1 ca SOS khác -> gọi luôn dự phòng ở T0
                if (primaryLoad >= 1 && backupUser != null) {
                    saveInternalStaffNotification(backupUser, req, "SOS mới · Cần dự phòng hỗ trợ",
                            "Chuyên viên trực chính đang xử lý ca khác, cần hỗ trợ SOS " + req.getRequestCode() + ".", now);
                    batches.add(new StaffPushBatch(StaffPushService.Kind.SOS_SURGE_BACKUP, List.of(backupUser.getUserId())));
                }
                return batches;
            }
            if (backupUser != null) {
                saveInternalStaffNotification(backupUser, req, "Tín hiệu SOS khẩn cấp mới",
                        "Chuyên viên trực chính không hoạt động, giao SOS " + req.getRequestCode() + " cho dự phòng.", now);
                batches.add(new StaffPushBatch(StaffPushService.Kind.SOS_NEW_ASSIGNMENT, List.of(backupUser.getUserId())));
                return batches;
            }
        }

        List<User> activeCounselors = userRepository.findActiveByRoleAndStatus(UserRole.COUNSELOR, UserStatus.ACTIVE);
        if (activeCounselors == null || activeCounselors.isEmpty()) {
            return List.of();
        }
        List<Integer> ids = new ArrayList<>();
        for (User c : activeCounselors) {
            saveInternalStaffNotification(c, req, "Tín hiệu SOS khẩn cấp mới",
                    "Có tín hiệu SOS " + req.getRequestCode() + " đang chờ tiếp nhận.", now);
            ids.add(c.getUserId());
        }
        batches.add(new StaffPushBatch(StaffPushService.Kind.SOS_NEW_ASSIGNMENT, ids));
        return batches;
    }

    private void saveInternalStaffNotification(User recipient, SupportRequest req, String title, String body, LocalDateTime now) {
        notificationRepository.save(Notification.builder()
                .recipientUser(recipient)
                .request(req)
                .type(NotificationType.SOS_INTERNAL)
                .title(title)
                .body(body)
                .status(NotificationStatus.SENT)
                .sentAt(now)
                .build());
    }

    private static User activeUserOf(Counselor counselor) {
        if (counselor == null || counselor.getUser() == null || !counselor.getUser().isActive()) {
            return null;
        }
        return counselor.getUser();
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

        List<EmergencyContact> activeContacts = emergencyContactRepository.findActiveByStudentId(studentId);
        boolean hasPermittedPrimary = activeContacts.stream().anyMatch(c ->
                Integer.valueOf(1).equals(c.getPriority())
                        && Boolean.TRUE.equals(c.getIsVerified())
                        && Boolean.TRUE.equals(c.getAlertPermission()));

        List<EmergencyContact> eligibleContacts = activeContacts.stream()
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

        LocalDateTime now = LocalDateTime.now(effectiveClock());
        User alertCreator = resolveAlertCreator(supportRequest);
        List<PreparedAlert> result = new ArrayList<>();

        for (EmergencyContact contact : eligibleContacts) {
            Optional<EmergencyAlert> existing = emergencyAlertRepository
                    .findByRequestRequestIdAndContactContactIdAndDeletedAtIsNull(requestId, contact.getContactId());
            if (existing.isPresent()) {
                continue;
            }

            try {
                // FR-33 (fn_alert_rules): gửi cho Priority 2 khi có Priority 1 hợp lệ bắt buộc có AlternateRecipientReason
                String alternateReason = (Integer.valueOf(2).equals(contact.getPriority()) && hasPermittedPrimary)
                        ? PRIORITY2_PARALLEL_REASON
                        : null;
                int deadlineMinutes = resolveContactResponseDeadlineMinutes();
                EmergencyAlert alert = EmergencyAlert.builder()
                        .request(supportRequest)
                        .recipientType(RecipientType.CONTACT)
                        .contact(contact)
                        .sharingBasis(SharingBasis.CONSENT)
                        .alternateRecipientReason(alternateReason)
                        .deliveryStatus(DeliveryStatus.PENDING)
                        .expiresAt(now.plusMinutes(deadlineMinutes))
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

    private boolean sendAndRecordOutcome(Integer requestId, PreparedAlert prepared) {
        if (prepared.tokens().isEmpty()) {
            txTemplate.executeWithoutResult(status -> markFailed(
                    prepared.alertId(),
                    prepared.contactUserId(),
                    requestId,
                    "NO_DEVICE_TOKEN",
                    "Người liên hệ chưa có device token"
            ));
            return false;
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
        return finalSent;
    }

    private void markSosNeedRecontactIfAllFailed(Integer requestId) {
        List<EmergencyAlert> activeAlerts = emergencyAlertRepository.findActiveContactAlertsWithUserByRequestId(requestId);
        boolean hasDeliveredOrPending = activeAlerts != null && activeAlerts.stream()
                .anyMatch(a -> a.getDeliveryStatus() == DeliveryStatus.DELIVERED || a.getDeliveryStatus() == DeliveryStatus.PENDING);
        if (hasDeliveredOrPending) {
            return;
        }
        SupportRequest req = supportRequestRepository.findByIdForUpdate(requestId).orElse(null);
        if (req == null) {
            return;
        }
        if (req.getStatus() == RequestStatus.PENDING
                || req.getStatus() == RequestStatus.ACKNOWLEDGED
                || req.getStatus() == RequestStatus.IN_PROGRESS) {
            req.setStatus(RequestStatus.NEED_RECONTACT);
            supportRequestRepository.save(req);
            systemLogService.log(
                    null,
                    "SOS_MARKED_NEED_RECONTACT",
                    "SupportRequest",
                    requestId,
                    LogResult.SUCCESS,
                    "Tất cả cảnh báo tới người liên hệ gửi thất bại"
            );
        }
    }

    private void markDelivered(Integer alertId, Integer recipientUserId, Integer requestId) {
        EmergencyAlert alert = emergencyAlertRepository.findById(alertId).orElse(null);
        if (alert == null) {
            return;
        }
        int deadlineMinutes = resolveContactResponseDeadlineMinutes();
        LocalDateTime now = LocalDateTime.now(effectiveClock());
        alert.setDeliveryStatus(DeliveryStatus.DELIVERED);
        alert.setSentAt(now);
        if (alert.getExpiresAt() != null && !alert.getExpiresAt().isAfter(now)) {
            alert.setExpiresAt(now.plusMinutes(deadlineMinutes));
        }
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
                null, // gửi FCM là việc của hệ thống; CreatedBy của cảnh báo tự động chỉ là chuyên viên dự phòng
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
        int deadlineMinutes = resolveContactResponseDeadlineMinutes();
        LocalDateTime now = LocalDateTime.now(effectiveClock());
        // ck_alert_sent: trạng thái DELIVERED và FAILED đều bắt buộc SentAt IS NOT NULL; ck_alert_expiry: ExpiresAt > SentAt
        alert.setDeliveryStatus(DeliveryStatus.FAILED);
        alert.setSentAt(now);
        if (alert.getExpiresAt() != null && !alert.getExpiresAt().isAfter(now)) {
            alert.setExpiresAt(now.plusMinutes(deadlineMinutes));
        }
        emergencyAlertRepository.save(alert);

        notificationRepository.save(Notification.builder()
                .recipientUser(alert.getContact().getUser())
                .request(alert.getRequest())
                .alert(alert)
                .type(NotificationType.CONTACT_ALERT)
                .status(NotificationStatus.FAILED)
                .errorCode(errorCode)
                .sentAt(now)
                .build());

        systemLogService.log(
                null, // gửi FCM là việc của hệ thống; CreatedBy của cảnh báo tự động chỉ là chuyên viên dự phòng
                "SOS_FCM_FAILED",
                TARGET_ALERTS,
                alertId,
                LogResult.DENIED,
                "requestId=" + requestId + ", recipientUserId=" + recipientUserId + ", code=" + errorCode + " | " + note
        );
    }

    private int resolveContactResponseDeadlineMinutes() {
        if (systemConfigRepository == null) {
            return ALERT_TTL_MINUTES;
        }
        return systemConfigRepository.findById(SystemConfigRepository.CONFIG_ID)
                .map(SystemConfig::getContactResponseDeadlineMinutes)
                .filter(m -> m > 0)
                .orElse(ALERT_TTL_MINUTES);
    }
}
