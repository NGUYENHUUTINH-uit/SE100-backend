package com.se100.se100backend.dto;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ForgotPasswordResponse {

    /** Email trường đã nhận mã OTP khôi phục */
    String email;
    LocalDateTime codeExpiresAt;
    /** Thời điểm sớm nhất được yêu cầu gửi lại mã */
    LocalDateTime resendAvailableAt;
    /** Thời hạn hiệu lực của mã OTP tính bằng giây (đồng bộ bộ đếm ngược trên app) */
    long ttlSeconds;
}
