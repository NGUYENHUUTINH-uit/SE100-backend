package com.se100.se100backend.service.impl;

import com.se100.se100backend.entity.DeviceToken;
import com.se100.se100backend.service.DeviceTokenService;
import com.se100.se100backend.service.FcmPushService;
import com.se100.se100backend.service.StaffPushService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class StaffPushServiceImpl implements StaffPushService {

    private static final long TTL_MILLIS = TimeUnit.MINUTES.toMillis(10);

    private final DeviceTokenService deviceTokenService;
    private final FcmPushService fcmPushService;

    @Override
    @Async
    public void pushSosEscalation(Collection<Integer> userIds, Kind kind, Integer requestId) {
        if (userIds == null || userIds.isEmpty()) {
            return;
        }
        // Màn hình khóa chỉ hiện nội dung chung chung: không tên sinh viên, không lý do
        FcmPushService.PushPayload payload = new FcmPushService.PushPayload(
                titleFor(kind),
                bodyFor(kind),
                Map.of("type", kind.name(), "requestId", String.valueOf(requestId)),
                FcmPushServiceImpl.CHANNEL_ID,
                TTL_MILLIS,
                true);
        int sent = 0;
        for (Integer userId : userIds) {
            try {
                for (DeviceToken token : deviceTokenService.findByUserId(userId)) {
                    FcmPushService.PushResult result = fcmPushService.sendNotification(token.getFcmToken(), payload);
                    if (result.status() == FcmPushService.Status.INVALID_TOKEN) {
                        deviceTokenService.deleteInvalidToken(token.getFcmToken());
                    } else if (result.status() == FcmPushService.Status.SENT) {
                        sent++;
                    }
                }
            } catch (Exception ex) {
                log.warn("[FCM] Không gửi được push {} cho userId={}: {}", kind, userId, ex.getMessage());
            }
        }
        log.info("[FCM] {} requestId={}: đã gửi {} push", kind, requestId, sent);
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
