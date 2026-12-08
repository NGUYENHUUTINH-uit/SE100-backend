package com.se100.se100backend.service;

public interface EmailService {

    /** Gửi mã OTP xác minh email trường. Ném EMAIL_SEND_FAILED nếu máy chủ mail từ chối. */
    void sendRegistrationCode(String to, String code, int ttlMinutes);

    /** Gửi mã OTP khôi phục mật khẩu tới email trường. Ném EMAIL_SEND_FAILED nếu máy chủ mail từ chối. */
    void sendPasswordResetCode(String to, String code, int ttlMinutes);

    /** Gửi email thông báo khẩn cấp / dự phòng; không ném ngoại lệ để tránh làm gián đoạn luồng SOS. */
    default boolean sendEmergencyNotification(String to, String subject, String body) {
        return false;
    }
}
