package com.se100.se100backend.service.impl;

import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.AndroidNotification;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.Notification;
import com.se100.se100backend.service.FcmPushService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class FcmPushServiceImpl implements FcmPushService {

    public static final String CHANNEL_ID = "sos_emergency_alerts";
    public static final long SOS_TTL_MILLIS = TimeUnit.MINUTES.toMillis(15);

    private static final String GENERIC_TITLE = "Cảnh báo khẩn cấp";
    private static final String GENERIC_BODY = "Bạn có một yêu cầu hỗ trợ khẩn cấp mới. Mở ứng dụng để xem chi tiết.";

    private final Optional<FirebaseMessaging> firebaseMessaging;

    @Override
    public PushResult sendSosAlert(String fcmToken, Integer alertId) {
        if (firebaseMessaging.isEmpty()) {
            return PushResult.notConfigured("FIREBASE_NOT_CONFIGURED");
        }

        Message message = Message.builder()
                .setToken(fcmToken)
                .setNotification(Notification.builder()
                        .setTitle(GENERIC_TITLE)
                        .setBody(GENERIC_BODY)
                        .build())
                .putData("type", "SOS_ALERT")
                .putData("alertId", String.valueOf(alertId))
                .setAndroidConfig(AndroidConfig.builder()
                        .setPriority(AndroidConfig.Priority.HIGH)
                        .setTtl(SOS_TTL_MILLIS)
                        .setNotification(AndroidNotification.builder()
                                .setChannelId(CHANNEL_ID)
                                .build())
                        .build())
                .build();

        try {
            firebaseMessaging.get().send(message);
            return PushResult.sent();
        } catch (FirebaseMessagingException ex) {
            MessagingErrorCode code = ex.getMessagingErrorCode();
            String codeName = code != null ? code.name() : "FCM_ERROR";
            if (code == MessagingErrorCode.UNREGISTERED || code == MessagingErrorCode.INVALID_ARGUMENT) {
                log.warn("[FCM] Token không còn hợp lệ cho alertId={}, errorCode={}", alertId, codeName);
                return PushResult.invalidToken(codeName);
            }
            log.warn("[FCM] Gửi thông báo thất bại cho alertId={}, errorCode={}", alertId, codeName);
            return PushResult.failed(codeName);
        } catch (Exception ex) {
            log.warn("[FCM] Lỗi không mong muốn khi gửi cho alertId={}: {}", alertId, ex.getMessage());
            return PushResult.failed("FCM_UNEXPECTED_ERROR");
        }
    }
}
