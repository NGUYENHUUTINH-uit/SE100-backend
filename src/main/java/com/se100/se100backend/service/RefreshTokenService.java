package com.se100.se100backend.service;

import com.se100.se100backend.entity.User;

import java.util.Optional;

public interface RefreshTokenService {

    /** Tạo refresh token mới cho user, trả về chuỗi gốc (DB chỉ lưu hash) */
    String create(User user);

    /**
     * Xoay vòng: thu hồi token cũ và cấp token mới.
     * Token đã bị thu hồi mà vẫn được dùng lại thì thu hồi toàn bộ token của user.
     */
    RotatedToken rotate(String rawToken);

    /** Thu hồi một token (logout). Trả về chủ token, rỗng nếu token không tồn tại hoặc đã bị thu hồi */
    Optional<User> revoke(String rawToken);

    void revokeAll(Integer userId);

    record RotatedToken(User user, String refreshToken) {
    }
}
