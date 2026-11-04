package com.se100.se100backend.dto;

import com.se100.se100backend.enums.DevicePlatform;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

/**
 * Đăng ký tài khoản người liên hệ. Chỉ thành công khi số điện thoại có lời mời của sinh viên
 * và mã OTP khớp với mã sinh viên vừa tạo trong lời mời đó.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ContactRegisterRequest implements DeviceRegistration {

    @NotBlank(message = "Số điện thoại không được để trống")
    @Size(max = 20)
    String phoneNumber;

    @NotBlank(message = "Vui lòng nhập mã trong lời mời")
    @Pattern(regexp = "^\\d{6}$", message = "Mã lời mời gồm 6 chữ số")
    String invitationCode;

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
