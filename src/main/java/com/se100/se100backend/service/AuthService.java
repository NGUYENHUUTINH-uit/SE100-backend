package com.se100.se100backend.service;

import com.se100.se100backend.dto.*;
import com.se100.se100backend.entity.User;

public interface AuthService {

    LoginResponse login(LoginRequest request);

    /** Đăng nhập cổng nhân sự: chỉ COUNSELOR và ADMIN */
    LoginResponse staffLogin(LoginRequest request);

    LoginResponse refresh(RefreshTokenRequest request);

    void logout(RefreshTokenRequest request);

    MeResponse getCurrentUser(User principal);

    void changePassword(User principal, ChangePasswordRequest request);
}
