package com.se100.se100backend.dto.device;

import com.se100.se100backend.enums.DevicePlatform;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class RegisterDeviceTokenRequest {

    @NotBlank(message = "FCM token không được để trống")
    @Size(max = 512, message = "FCM token vượt quá độ dài cho phép")
    String fcmToken;

    @NotNull(message = "Platform thiết bị không được để trống")
    DevicePlatform platform;
}
