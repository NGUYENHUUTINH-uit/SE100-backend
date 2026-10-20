package com.se100.se100backend.service;

public interface PhoneVerificationService {

    /**
     * Kiểm tra ID token do Firebase Phone Auth cấp sau khi người dùng nhập đúng OTP.
     *
     * @return số điện thoại đã xác minh, dạng E.164 (+84...)
     */
    String verifyPhoneNumber(String firebaseIdToken);
}
