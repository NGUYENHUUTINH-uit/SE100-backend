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

import java.util.Map;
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
        return sendNotification(
                fcmToken,
                new PushPayload(
                        GENERIC_TITLE,
                        GENERIC_BODY,
                        Map.of("type", "SOS_ALERT", "alertId", String.valueOf(alertId)),
                        CHANNEL_ID,
                        SOS_TTL_MILLIS,
                        true
                )
        );
    }

    @Override
    public PushResult sendNotification(String fcmToken, PushPayload payload) {
        if (firebaseMessaging.isEmpty()) {
            return PushResult.notConfigured("FIREBASE_NOT_CONFIGURED");
        }

        Message.Builder builder = Message.builder()
                .setToken(fcmToken)
                .setNotification(Notification.builder()
                        .setTitle(payload.title())
                        .setBody(payload.body())
                        .build())
                .setAndroidConfig(AndroidConfig.builder()
                        .setPriority(payload.highPriority() ? AndroidConfig.Priority.HIGH : AndroidConfig.Priority.NORMAL)
                        .setTtl(payload.ttlMillis())
                        .setNotification(AndroidNotification.builder()
                                .setChannelId(payload.channelId())
                                .build())
                        .build());

        if (payload.data() != null && !payload.data().isEmpty()) {
            builder.putAllData(payload.data());
        }

        try {
            firebaseMessaging.get().send(builder.build());
            return PushResult.sent();
        } catch (FirebaseMessagingException ex) {
            MessagingErrorCode code = ex.getMessagingErrorCode();
            String codeName = code != null ? code.name() : "FCM_ERROR";
            if (code == MessagingErrorCode.UNREGISTERED || code == MessagingErrorCode.INVALID_ARGUMENT) {
                log.warn("[FCM] Token không còn hợp lệ, errorCode={}", codeName);
                return PushResult.invalidToken(codeName);
            }
            log.warn("[FCM] Gửi thông báo thất bại, errorCode={}", codeName);
            return PushResult.failed(codeName);
        } catch (Exception ex) {
            log.warn("[FCM] Lỗi không mong muốn khi gửi FCM: {}", ex.getMessage());
            return PushResult.failed("FCM_UNEXPECTED_ERROR");
        }
    }
}
