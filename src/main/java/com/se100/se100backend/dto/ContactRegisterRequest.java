package com.se100.se100backend.dto;

import com.se100.se100backend.enums.DevicePlatform;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

/**
 * Đăng ký tài khoản người liên hệ. Số điện thoại KHÔNG gửi trực tiếp mà lấy từ Firebase ID token,
 * nên chỉ số đã xác minh OTP mới tạo được tài khoản.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ContactRegisterRequest implements DeviceRegistration {

    @NotBlank(message = "Thiếu mã xác minh số điện thoại từ Firebase")
    String firebaseIdToken;

    @NotBlank(message = "Mật khẩu không được để trống")
    @Size(min = PasswordPolicy.MIN_LENGTH, max = PasswordPolicy.MAX_LENGTH, message = PasswordPolicy.LENGTH_MESSAGE)
    @Pattern(regexp = PasswordPolicy.REGEX, message = PasswordPolicy.REGEX_MESSAGE)
    String password;

    @NotBlank(message = "Xác nhận mật khẩu không được để trống")
    String confirmPassword;

    @Size(max = 512)
    String fcmToken;

    DevicePlatform platform;
}
