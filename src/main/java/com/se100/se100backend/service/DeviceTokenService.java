package com.se100.se100backend.service;

import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.DevicePlatform;

public interface DeviceTokenService {

    /**
     * Gắn FCM token của thiết bị cho user. Token đã thuộc user khác (đổi tài khoản trên cùng máy)
     * thì chuyển sang user mới, để cảnh báo không gửi nhầm người.
     */
    void register(User user, String fcmToken, DevicePlatform platform);

    /** Gỡ token khi đăng xuất. Chỉ xoá nếu token thuộc đúng user đó */
    void unregister(Integer userId, String fcmToken);
}
