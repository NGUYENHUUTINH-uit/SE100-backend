package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.avatar.AvatarUploadResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.entity.UserAvatar;
import com.se100.se100backend.service.UserAvatarService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Optional;
import java.util.concurrent.TimeUnit;

@RestController
@RequiredArgsConstructor
@Tag(name = "Ảnh đại diện người dùng", description = "Tải lên, xóa và truy xuất ảnh đại diện cho cả 4 vai trò")
public class UserAvatarController {

    private final UserAvatarService userAvatarService;

    @Operation(summary = "Tải lên hoặc cập nhật ảnh đại diện cá nhân (tối đa 5MB, chuẩn hóa JPEG 256×256)")
    @PostMapping(value = "/api/v1/auth/me/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<AvatarUploadResponse>> uploadAvatar(
            @AuthenticationPrincipal User user,
            @RequestParam("file") MultipartFile file
    ) {
        AvatarUploadResponse response = userAvatarService.uploadAvatar(user, file);
        return ResponseEntity.ok(ApiResponse.success("Đã cập nhật ảnh đại diện", response));
    }

    @Operation(summary = "Xóa ảnh đại diện cá nhân")
    @DeleteMapping("/api/v1/auth/me/avatar")
    public ResponseEntity<ApiResponse<Void>> deleteAvatar(@AuthenticationPrincipal User user) {
        userAvatarService.deleteAvatar(user);
        return ResponseEntity.ok(ApiResponse.success("Đã xóa ảnh đại diện", null));
    }

    @Operation(summary = "Lấy ảnh đại diện công khai của người dùng theo UserID")
    @GetMapping("/api/v1/users/{userId}/avatar")
    public ResponseEntity<byte[]> getAvatar(@PathVariable Integer userId) {
        Optional<UserAvatar> avatarOpt = userAvatarService.getActiveUserAvatar(userId);
        if (avatarOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        UserAvatar avatar = avatarOpt.get();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(avatar.getContentType()))
                .cacheControl(CacheControl.maxAge(1, TimeUnit.HOURS).cachePublic())
                .body(avatar.getImageData());
    }
}
