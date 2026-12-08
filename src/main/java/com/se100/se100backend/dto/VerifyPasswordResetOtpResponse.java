package com.se100.se100backend.dto;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class VerifyPasswordResetOtpResponse {

    String email;
    String resetToken;
    LocalDateTime resetTokenExpiresAt;
}
