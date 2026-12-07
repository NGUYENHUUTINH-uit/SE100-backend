package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.config.AdminConfigResponse;
import com.se100.se100backend.dto.config.UpdateAdminConfigRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.service.AdminConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/config")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin - Cấu hình vận hành", description = "FR-44: quản lý giờ phục vụ, hotline khẩn cấp và ngưỡng leo thang SLA")
public class AdminConfigController {

    private final AdminConfigService adminConfigService;

    @Operation(summary = "Đọc cấu hình vận hành và danh sách giờ phục vụ")
    @GetMapping
    public ResponseEntity<ApiResponse<AdminConfigResponse>> get() {
        return ResponseEntity.ok(ApiResponse.success(adminConfigService.getConfig()));
    }

    @Operation(summary = "Cập nhật cấu hình vận hành và giờ phục vụ")
    @PutMapping
    public ResponseEntity<ApiResponse<AdminConfigResponse>> update(
            @AuthenticationPrincipal User admin,
            @Valid @RequestBody UpdateAdminConfigRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Đã lưu cấu hình vận hành",
                adminConfigService.updateConfig(admin, request)));
    }
}
