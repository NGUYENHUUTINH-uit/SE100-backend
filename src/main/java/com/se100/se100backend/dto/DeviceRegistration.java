package com.se100.se100backend.dto;

import com.se100.se100backend.enums.DevicePlatform;

/**
 * Request đăng nhập từ ứng dụng có thể gửi kèm FCM token để nhận thông báo (SOS, cảnh báo).
 * Cả hai trường đều tuỳ chọn, nhưng có fcmToken thì bắt buộc có platform.
 */
public interface DeviceRegistration {

    String getFcmToken();

    DevicePlatform getPlatform();
}
