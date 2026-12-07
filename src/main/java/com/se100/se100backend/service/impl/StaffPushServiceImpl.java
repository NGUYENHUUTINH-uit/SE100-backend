package com.se100.se100backend.service.impl;

import com.se100.se100backend.entity.DeviceToken;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.NotifyMethod;
import com.se100.se100backend.repository.SystemConfigRepository;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.service.DeviceTokenService;
import com.se100.se100backend.service.EmailService;
import com.se100.se100backend.service.FcmPushService;
import com.se100.se100backend.service.StaffPushService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class StaffPushServiceImpl implements StaffPushService {

    private static final long TTL_MILLIS = TimeUnit.MINUTES.toMillis(10);

    private final DeviceTokenService deviceTokenService;
    private final FcmPushService fcmPushService;
    private final SystemConfigRepository systemConfigRepository;
    private final UserRepository userRepository;
    private final EmailService emailService;

    public StaffPushServiceImpl(DeviceTokenService deviceTokenService, FcmPushService fcmPushService) {
        this(deviceTokenService, fcmPushService, null, null, null);
    }

    @Autowired
    public StaffPushServiceImpl(
            DeviceTokenService deviceTokenService,
            FcmPushService fcmPushService,
            SystemConfigRepository systemConfigRepository,
            UserRepository userRepository,
            EmailService emailService
    ) {
        this.deviceTokenService = deviceTokenService;
        this.fcmPushService = fcmPushService;
        this.systemConfigRepository = systemConfigRepository;
        this.userRepository = userRepository;
        this.emailService = emailService;
    }

    @Override
    @Async
    public void pushSosEscalation(Collection<Integer> userIds, Kind kind, Integer requestId) {
        if (userIds == null || userIds.isEmpty()) {
            return;
        }
        NotifyMethod notiMethod = resolveNotifyMethod();
        // Màn hình khóa chỉ hiện nội dung chung chung: không tên sinh viên, không lý do
        String title = titleFor(kind);
        String body = bodyFor(kind);
        FcmPushService.PushPayload payload = new FcmPushService.PushPayload(
                title,
                body,
                Map.of("type", kind.name(), "requestId", String.valueOf(requestId)),
                FcmPushServiceImpl.CHANNEL_ID,
                TTL_MILLIS,
                true);
        int sent = 0;
        int emailed = 0;
        for (Integer userId : userIds) {
            int sentForUser = 0;
            try {
                for (DeviceToken token : deviceTokenService.findByUserId(userId)) {
                    FcmPushService.PushResult result = fcmPushService.sendNotification(token.getFcmToken(), payload);
                    if (result.status() == FcmPushService.Status.INVALID_TOKEN) {
                        deviceTokenService.deleteInvalidToken(token.getFcmToken());
                    } else if (result.status() == FcmPushService.Status.SENT) {
                        sent++;
                        sentForUser++;
                    }
                }
            } catch (Exception ex) {
                log.warn("[FCM] Không gửi được push {} cho userId={}: {}", kind, userId, ex.getMessage());
            }
            if ((notiMethod == NotifyMethod.EMAIL || sentForUser == 0) && emailService != null && userRepository != null) {
                try {
                    User user = userRepository.findById(userId).orElse(null);
                    if (user != null && user.getUsername() != null && user.getUsername().contains("@")) {
                        if (emailService.sendEmergencyNotification(user.getUsername(), title, body)) {
                            emailed++;
                        }
                    }
                } catch (Exception ex) {
                    log.warn("[EMAIL] Không gửi được email dự phòng {} cho userId={}: {}", kind, userId, ex.getMessage());
                }
            }
        }
        log.info("[FCM] {} requestId={}: đã gửi {} push, {} email", kind, requestId, sent, emailed);
    }

    private NotifyMethod resolveNotifyMethod() {
        if (systemConfigRepository == null) {
            return NotifyMethod.PUSH;
        }
        return systemConfigRepository.findById(SystemConfigRepository.CONFIG_ID)
                .map(c -> c.getNotiMethod() != null ? c.getNotiMethod() : NotifyMethod.PUSH)
                .orElse(NotifyMethod.PUSH);
    }

    private static String titleFor(Kind kind) {
        return switch (kind) {
            case SOS_NEW_ASSIGNMENT -> "Tín hiệu SOS khẩn cấp mới";
            case SOS_SURGE_BACKUP -> "SOS mới · Cần dự phòng hỗ trợ";
            case SOS_BACKUP_ESCALATION -> "SOS cần chuyên viên dự phòng";
            case SOS_OVERDUE_ESCALATION -> "SOS quá hạn tiếp nhận";
        };
    }

    private static String bodyFor(Kind kind) {
        return switch (kind) {
            case SOS_NEW_ASSIGNMENT -> "Sinh viên vừa kích hoạt SOS. Mở trang chuyên viên để tiếp nhận ngay.";
            case SOS_SURGE_BACKUP -> "Chuyên viên trực chính đang xử lý ca khác. Mở trang chuyên viên để tiếp nhận.";
            case SOS_BACKUP_ESCALATION, SOS_OVERDUE_ESCALATION -> "Có sự kiện SOS chưa được tiếp nhận. Mở trang chuyên viên để xử lý.";
        };
    }
}
