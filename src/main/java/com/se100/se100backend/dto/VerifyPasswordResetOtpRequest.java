package com.se100.se100backend.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class VerifyPasswordResetOtpRequest {

    @NotBlank(message = "Email trường không được để trống")
    @Email(message = "Email không đúng định dạng")
    String email;

    @NotBlank(message = "Vui lòng nhập mã xác minh")
    @Pattern(regexp = "^\\d{6}$", message = "Mã xác minh gồm 6 chữ số")
    String otp;
}
