package com.se100.se100backend.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ResetPasswordRequest {

    @NotBlank(message = "Email trường không được để trống")
    @Email(message = "Email không đúng định dạng")
    String email;

    @NotBlank(message = "Phiên đặt lại mật khẩu không hợp lệ")
    String resetToken;

    @NotBlank(message = "Mật khẩu mới không được để trống")
    @Size(min = PasswordPolicy.MIN_LENGTH, max = PasswordPolicy.MAX_LENGTH, message = PasswordPolicy.LENGTH_MESSAGE)
    @Pattern(regexp = PasswordPolicy.REGEX, message = PasswordPolicy.REGEX_MESSAGE)
    String newPassword;

    @NotBlank(message = "Xác nhận mật khẩu mới không được để trống")
    String confirmNewPassword;

    @Builder.Default
    Boolean logoutAllDevices = true;
}
