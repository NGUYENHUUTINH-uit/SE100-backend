package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.notification.StudentNotificationItemResponse;
import com.se100.se100backend.dto.notification.StudentNotificationsResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.service.StudentNotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/students/me/notifications")
@RequiredArgsConstructor
@PreAuthorize("hasRole('STUDENT')")
@Tag(name = "Sinh viên - Thông báo lịch hẹn", description = "Xem hộp thư thông báo lịch hẹn và đánh dấu đã đọc (FR-20, SE1-32)")
public class StudentNotificationController {

    private final StudentNotificationService studentNotificationService;

    @Operation(summary = "Danh sách tối đa 20 thông báo lịch hẹn mới nhất và số thông báo chưa đọc")
    @GetMapping
    public ResponseEntity<ApiResponse<StudentNotificationsResponse>> listMyNotifications(
            @AuthenticationPrincipal User studentUser
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                studentNotificationService.listMyNotifications(studentUser)));
    }

    @Operation(summary = "Đánh dấu một thông báo lịch hẹn là đã đọc")
    @PatchMapping("/{notificationId}/read")
    public ResponseEntity<ApiResponse<StudentNotificationItemResponse>> markAsRead(
            @AuthenticationPrincipal User studentUser,
            @PathVariable Integer notificationId
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                studentNotificationService.markAsRead(studentUser, notificationId)));
    }

    @Operation(summary = "Đánh dấu tất cả thông báo lịch hẹn là đã đọc")
    @PatchMapping("/read-all")
    public ResponseEntity<ApiResponse<Void>> markAllAsRead(
            @AuthenticationPrincipal User studentUser
    ) {
        studentNotificationService.markAllAsRead(studentUser);
        return ResponseEntity.ok(ApiResponse.success("Đã đánh dấu tất cả thông báo là đã đọc", null));
    }
}
