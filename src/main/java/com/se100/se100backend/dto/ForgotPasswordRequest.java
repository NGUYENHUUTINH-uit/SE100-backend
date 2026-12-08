package com.se100.se100backend.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ForgotPasswordRequest {

    @NotBlank(message = "Mã sinh viên không được để trống")
    @Size(max = 50)
    String studentCode;

    @NotBlank(message = "Email trường không được để trống")
    @Email(message = "Email không đúng định dạng")
    @Size(max = 255)
    String email;
}
