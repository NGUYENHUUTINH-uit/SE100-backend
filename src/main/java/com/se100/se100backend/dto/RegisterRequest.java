package com.se100.se100backend.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

/**
 * Bước 1 đăng ký: đối chiếu MSSV + email với Student_Roster rồi gửi OTP về email trường.
 * Mật khẩu KHÔNG gửi ở bước này mà ở bước xác minh, để người không đọc được email trường
 * không thể đăng ký trước bằng mật khẩu của mình. Gọi lại cũng là "gửi lại mã".
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class RegisterRequest {

    @NotBlank(message = "Mã số sinh viên không được để trống")
    @Size(max = 20)
    String studentCode;

    @NotBlank(message = "Email trường không được để trống")
    @Email(message = "Email không đúng định dạng")
    @Size(max = 255)
    String email;

    @Size(max = 150)
    String fullName;

    @Size(max = 20)
    String phoneNumber;
}
