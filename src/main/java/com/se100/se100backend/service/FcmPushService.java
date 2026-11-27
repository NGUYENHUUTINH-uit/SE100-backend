package com.se100.se100backend.service;

public interface FcmPushService {

    enum Status {
        SENT,
        INVALID_TOKEN,
        NOT_CONFIGURED,
        FAILED
    }

    record PushResult(Status status, String errorCode) {
        public static PushResult sent() {
            return new PushResult(Status.SENT, null);
        }

        public static PushResult invalidToken(String errorCode) {
            return new PushResult(Status.INVALID_TOKEN, errorCode);
        }

        public static PushResult notConfigured(String errorCode) {
            return new PushResult(Status.NOT_CONFIGURED, errorCode);
        }

        public static PushResult failed(String errorCode) {
            return new PushResult(Status.FAILED, errorCode);
        }
    }

    /**
     * Gửi thông báo FCM ưu tiên cao tới một thiết bị của Người liên hệ.
     * Payload tối giản, chỉ chứa alertId và nội dung chung chung, không lộ thông tin nhạy cảm.
     */
    PushResult sendSosAlert(String fcmToken, Integer alertId);
}
