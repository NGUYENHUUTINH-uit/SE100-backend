package com.se100.se100backend.dto;

import com.se100.se100backend.enums.ConsentScope;
import com.se100.se100backend.enums.DevicePlatform;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.Set;

/**
 * Bước 2 đăng ký: nhập OTP đã gửi về email trường, đặt mật khẩu và đồng ý đủ 4 phạm vi dữ liệu.
 * DB (trigger fn_student_activation) chỉ cho kích hoạt khi email đã xác minh VÀ đủ 4 chấp thuận (FR-01, FR-03).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class VerifyRegistrationRequest implements DeviceRegistration {

    @NotBlank(message = "Email trường không được để trống")
    @Email(message = "Email không đúng định dạng")
    String email;

    @NotBlank(message = "Vui lòng nhập mã xác minh")
    @Pattern(regexp = "^\\d{6}$", message = "Mã xác minh gồm 6 chữ số")
    String otp;

    @NotBlank(message = "Mật khẩu không được để trống")
    @Size(min = PasswordPolicy.MIN_LENGTH, max = PasswordPolicy.MAX_LENGTH, message = PasswordPolicy.LENGTH_MESSAGE)
    @Pattern(regexp = PasswordPolicy.REGEX, message = PasswordPolicy.REGEX_MESSAGE)
    String password;

    @NotBlank(message = "Xác nhận mật khẩu không được để trống")
    String confirmPassword;

    /** Phải gồm đủ 4 phạm vi: DATA_PURPOSE, WORKING_HOURS, PROFILE_VIEWERS, ALERT_CONDITIONS */
    @NotEmpty(message = "Vui lòng đồng ý các phạm vi sử dụng dữ liệu")
    Set<ConsentScope> consentScopes;

    @Size(max = 50)
    String policyVersion;

    @Size(max = 512)
    String fcmToken;

    DevicePlatform platform;
}
