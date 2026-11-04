package com.se100.se100backend.service;

import com.se100.se100backend.dto.*;
import com.se100.se100backend.entity.User;

public interface AuthService {

    LoginResponse login(LoginRequest request);

    /** Bước 1 đăng ký sinh viên: đối chiếu Roster và gửi OTP về email trường */
    RegisterResponse register(RegisterRequest request);

    /** Bước 2 đăng ký sinh viên: xác minh OTP, đặt mật khẩu, kích hoạt và đăng nhập luôn */
    LoginResponse verifyRegistration(VerifyRegistrationRequest request);

    /** Đăng nhập cổng nhân sự: chỉ COUNSELOR và ADMIN */
    LoginResponse staffLogin(LoginRequest request);

    /** Đăng nhập app sinh viên bằng MSSV hoặc email trường */
    LoginResponse studentLogin(StudentLoginRequest request);

    /** Đăng nhập cổng phản hồi của người liên hệ bằng số điện thoại */
    LoginResponse contactLogin(ContactLoginRequest request);

    /** Tạo tài khoản người liên hệ bằng số điện thoại được sinh viên mời + mã OTP trong lời mời */
    LoginResponse registerContact(ContactRegisterRequest request);

    LoginResponse refresh(RefreshTokenRequest request);

    void logout(RefreshTokenRequest request);

    MeResponse getCurrentUser(User principal);

    void changePassword(User principal, ChangePasswordRequest request);
}
