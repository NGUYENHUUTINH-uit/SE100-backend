package com.se100.se100backend.dto;

import com.se100.se100backend.enums.DevicePlatform;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class StudentLoginRequest implements DeviceRegistration {

    @NotBlank(message = "Vui lòng nhập MSSV hoặc email trường")
    @Size(max = 255)
    String identifier;

    @NotBlank(message = "Mật khẩu không được để trống")
    String password;

    @Size(max = 512)
    String fcmToken;

    DevicePlatform platform;
}
