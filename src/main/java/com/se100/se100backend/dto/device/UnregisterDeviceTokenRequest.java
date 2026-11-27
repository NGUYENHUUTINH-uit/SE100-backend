package com.se100.se100backend.dto.device;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class UnregisterDeviceTokenRequest {

    @NotBlank(message = "FCM token không được để trống")
    @Size(max = 512, message = "FCM token vượt quá độ dài cho phép")
    String fcmToken;
}
