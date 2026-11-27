package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.device.RegisterDeviceTokenRequest;
import com.se100.se100backend.dto.device.UnregisterDeviceTokenRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.service.DeviceTokenService;
import com.se100.se100backend.service.SystemLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/devices/token")
@RequiredArgsConstructor
@Tag(name = "Thiết bị - FCM Token", description = "Đăng ký, cập nhật và gỡ bỏ FCM Device Token (SE1-36)")
public class DeviceTokenController {

    private final DeviceTokenService deviceTokenService;
    private final SystemLogService systemLogService;

    @Operation(summary = "Đăng ký hoặc cập nhật FCM token cho tài khoản đang đăng nhập (STUDENT / CONTACT)")
    @PutMapping
    public ResponseEntity<ApiResponse<Void>> registerToken(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody RegisterDeviceTokenRequest request
    ) {
        deviceTokenService.register(user, request.getFcmToken().trim(), request.getPlatform());
        systemLogService.log(
                user,
                "REGISTER_DEVICE_TOKEN",
                "Device_Tokens",
                user.getUserId(),
                LogResult.SUCCESS,
                "platform=" + request.getPlatform()
        );
        return ResponseEntity.ok(ApiResponse.success("Đã cập nhật token thiết bị", null));
    }

    @Operation(summary = "Gỡ FCM token khi đăng xuất (truyền qua body, không đưa token vào URL)")
    @PostMapping("/unregister")
    public ResponseEntity<ApiResponse<Void>> unregisterToken(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody UnregisterDeviceTokenRequest request
    ) {
        deviceTokenService.unregister(user.getUserId(), request.getFcmToken().trim());
        systemLogService.log(
                user,
                "UNREGISTER_DEVICE_TOKEN",
                "Device_Tokens",
                user.getUserId(),
                LogResult.SUCCESS,
                null
        );
        return ResponseEntity.ok(ApiResponse.success("Đã gỡ token thiết bị", null));
    }
}
