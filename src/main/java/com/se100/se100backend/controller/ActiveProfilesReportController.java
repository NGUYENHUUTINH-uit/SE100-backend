package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.report.ActiveProfilesReportResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.service.ActiveProfilesReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reports/active-profiles")
@RequiredArgsConstructor
// FR-50: chuyên viên chỉ thấy hồ sơ mình phụ trách; quản trị viên không xem hồ sơ (BR-11)
@PreAuthorize("hasRole('COUNSELOR')")
@Tag(name = "Báo cáo & Thống kê", description = "SE1-48 (FR-50): báo cáo hồ sơ đang hỗ trợ")
public class ActiveProfilesReportController {

    private final ActiveProfilesReportService activeProfilesReportService;

    @Operation(summary = "Báo cáo hồ sơ đang hỗ trợ của chuyên viên đang đăng nhập (SE1-48)",
            description = "Hồ sơ IN_PROGRESS, chuyên viên phụ trách, phiên hỗ trợ gần nhất và ngày theo dõi tiếp theo; "
                    + "hồ sơ quá hạn theo dõi xếp đầu.")
    @GetMapping
    public ResponseEntity<ApiResponse<ActiveProfilesReportResponse>> getReport(@AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(ApiResponse.success(activeProfilesReportService.getReport(currentUser)));
    }
}
