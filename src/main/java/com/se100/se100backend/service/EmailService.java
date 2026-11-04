package com.se100.se100backend.service;

public interface EmailService {

    /** Gửi mã OTP xác minh email trường. Ném EMAIL_SEND_FAILED nếu máy chủ mail từ chối. */
    void sendRegistrationCode(String to, String code, int ttlMinutes);
}
