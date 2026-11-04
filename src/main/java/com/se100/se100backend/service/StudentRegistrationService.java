package com.se100.se100backend.service;

import com.se100.se100backend.dto.RegisterRequest;
import com.se100.se100backend.dto.RegisterResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.ConsentScope;

import java.util.Set;

/**
 * Đăng ký tài khoản sinh viên (US01, FR-01): đối chiếu Student_Roster -> gửi OTP về email trường
 * -> sinh viên nhập OTP và đặt mật khẩu thì tài khoản mới được kích hoạt.
 */
public interface StudentRegistrationService {

    /** Tạo (hoặc dùng lại) tài khoản PENDING và gửi mã OTP. Gọi lại = gửi lại mã, có thời gian chờ. */
    Started start(RegisterRequest request);

    /**
     * Kiểm tra OTP, ghi 4 chấp thuận dữ liệu, đặt mật khẩu rồi kích hoạt tài khoản.
     * Sai mã / không có tài khoản chờ xác minh đều trả cùng một lỗi.
     */
    User verify(String email, String otp, String rawPassword, Set<ConsentScope> consentScopes, String policyVersion);

    record Started(User user, RegisterResponse response) {
    }
}
