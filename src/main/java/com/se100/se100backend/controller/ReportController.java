package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.report.AppointmentsReportResponse;
import com.se100.se100backend.dto.report.CounselorOptionDto;
import com.se100.se100backend.dto.report.CreateReportExportRequest;
import com.se100.se100backend.dto.report.ReportExportResponse;
import com.se100.se100backend.dto.report.SupportDemandReportResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.service.ReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/reports")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('COUNSELOR', 'ADMIN')")
@Tag(name = "Báo cáo & Thống kê", description = "SE1-45, SE1-46, SE1-75 (FR-47, FR-48, FR-51, FR-52): báo cáo tổng hợp và nhật ký xuất PDF")
public class ReportController {

    private final ReportService reportService;

    @Operation(summary = "Báo cáo nhu cầu hỗ trợ theo kỳ (SE1-45)")
    @GetMapping("/support-demand")
    public ResponseEntity<ApiResponse<SupportDemandReportResponse>> getSupportDemandReport(
            @AuthenticationPrincipal User currentUser,
            @Parameter(description = "Từ ngày (YYYY-MM-DD)", required = true)
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodFrom,
            @Parameter(description = "Đến ngày (YYYY-MM-DD)", required = true)
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodTo) {
        return ResponseEntity.ok(ApiResponse.success(
                reportService.getSupportDemandReport(currentUser, periodFrom, periodTo)));
    }

    @Operation(summary = "Báo cáo lịch hẹn theo trạng thái, tháng và chuyên viên (SE1-46, SE1-75)")
    @GetMapping("/appointments")
    public ResponseEntity<ApiResponse<AppointmentsReportResponse>> getAppointmentsReport(
            @AuthenticationPrincipal User currentUser,
            @Parameter(description = "Từ ngày (YYYY-MM-DD)", required = true)
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodFrom,
            @Parameter(description = "Đến ngày (YYYY-MM-DD)", required = true)
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodTo,
            @Parameter(description = "Lọc theo chuyên viên thực hiện (tùy chọn)")
            @RequestParam(required = false) Integer counselorId) {
        return ResponseEntity.ok(ApiResponse.success(
                reportService.getAppointmentsReport(currentUser, periodFrom, periodTo, counselorId)));
    }

    @Operation(summary = "Danh sách chuyên viên cho bộ lọc báo cáo lịch hẹn")
    @GetMapping("/counselors")
    public ResponseEntity<ApiResponse<List<CounselorOptionDto>>> listActiveCounselors() {
        return ResponseEntity.ok(ApiResponse.success(reportService.listActiveCounselors()));
    }

    @Operation(summary = "Ghi nhận nhật ký xem / xuất PDF báo cáo (FR-51)")
    @PostMapping("/exports")
    public ResponseEntity<ApiResponse<ReportExportResponse>> recordExport(
            @AuthenticationPrincipal User currentUser,
            @Valid @RequestBody CreateReportExportRequest request) {
        ReportExportResponse response = reportService.recordExport(currentUser, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.<ReportExportResponse>builder()
                        .code(HttpStatus.CREATED.value())
                        .message("Đã ghi nhận xuất báo cáo")
                        .data(response)
                        .build());
    }
}
