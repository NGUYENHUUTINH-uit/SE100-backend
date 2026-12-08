package com.se100.se100backend.service;

import com.se100.se100backend.dto.ForgotPasswordRequest;
import com.se100.se100backend.dto.ForgotPasswordResponse;
import com.se100.se100backend.dto.ResetPasswordRequest;
import com.se100.se100backend.dto.VerifyPasswordResetOtpResponse;
import com.se100.se100backend.entity.User;

public interface PasswordResetService {

    /** Đối chiếu tài khoản sinh viên đang hoạt động, sinh OTP 6 số và gửi qua email trường. */
    Requested requestReset(ForgotPasswordRequest request);

    /** Xác thực OTP 6 số và cấp reset token dùng một lần để đổi mật khẩu. */
    Verified verifyOtp(String email, String otp);

    /** Đổi mật khẩu bằng reset token dùng một lần và thu hồi refresh token nếu yêu cầu. */
    User resetPassword(ResetPasswordRequest request);

    record Requested(User user, ForgotPasswordResponse response) {
    }

    record Verified(User user, VerifyPasswordResetOtpResponse response) {
    }
}
