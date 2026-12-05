package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.report.EmergencyAlertsReportResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.service.EmergencyAlertReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/reports/emergency-alerts")
@RequiredArgsConstructor
// BR-11: quản trị viên không được xem dữ liệu xử lý khẩn cấp, chỉ chuyên viên tâm lý
@PreAuthorize("hasRole('COUNSELOR')")
@Tag(name = "Báo cáo & Thống kê", description = "SE1-47 (FR-49): báo cáo cảnh báo khẩn cấp")
public class EmergencyAlertReportController {

    private final EmergencyAlertReportService emergencyAlertReportService;

    @Operation(summary = "Báo cáo cảnh báo khẩn cấp theo kỳ (SE1-47)",
            description = "Sự kiện theo nguồn và trạng thái, cảnh báo FCM đã giao / gửi lỗi, người nhận đã xác nhận; "
                    + "kèm danh sách sự kiện chưa có người tiếp nhận hoặc cần liên hệ lại (gồm cả sự kiện tạo trước kỳ còn mở).")
    @GetMapping
    public ResponseEntity<ApiResponse<EmergencyAlertsReportResponse>> getReport(
            @AuthenticationPrincipal User currentUser,
            @Parameter(description = "Từ ngày (YYYY-MM-DD)", required = true)
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodFrom,
            @Parameter(description = "Đến ngày (YYYY-MM-DD)", required = true)
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodTo) {
        return ResponseEntity.ok(ApiResponse.success(
                emergencyAlertReportService.getReport(currentUser, periodFrom, periodTo)));
    }
}
