package com.se100.se100backend.dto;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class RegisterResponse {

    /** Email trường đã nhận mã OTP */
    String email;
    LocalDateTime codeExpiresAt;
    /** Thời điểm sớm nhất được yêu cầu gửi lại mã */
    LocalDateTime resendAvailableAt;
}
