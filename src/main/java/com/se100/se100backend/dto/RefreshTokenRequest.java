package com.se100.se100backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class RefreshTokenRequest {

    @NotBlank(message = "Refresh token không được để trống")
    String refreshToken;

    /** Tuỳ chọn khi logout: gỡ FCM token của thiết bị này để không nhận thông báo nữa */
    @Size(max = 512)
    String fcmToken;
}
