package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.config.AdminConfigResponse;
import com.se100.se100backend.dto.shift.CurrentShiftResponse;
import com.se100.se100backend.dto.shift.MyDutyShiftResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.service.AdminConfigService;
import com.se100.se100backend.service.DutyShiftService;
import io.swagger.v3.oas.annotations.Operation;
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
import java.util.List;

@RestController
@RequestMapping("/api/v1/counselor/shifts")
@RequiredArgsConstructor
@PreAuthorize("hasRole('COUNSELOR')")
@Tag(name = "Chuyên viên - Ca trực SOS", description = "Xem ca trực hiện tại, lịch trực cá nhân và cấu hình SLA vận hành")
public class CounselorDutyShiftController {

    private final DutyShiftService dutyShiftService;
    private final AdminConfigService adminConfigService;

    @Operation(summary = "Danh sách ca trực SOS của chuyên viên hiện tại trong khoảng ngày [from, to]")
    @GetMapping("/me")
    public ResponseEntity<ApiResponse<List<MyDutyShiftResponse>>> myShifts(
            @AuthenticationPrincipal User counselor,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(ApiResponse.success(dutyShiftService.listMyShifts(counselor, from, to)));
    }

    @Operation(summary = "Ca trực hiện tại và trạng thái trực của tôi (PRIMARY / BACKUP / OFF_DUTY)")
    @GetMapping("/current")
    public ResponseEntity<ApiResponse<CurrentShiftResponse>> currentShift(
            @AuthenticationPrincipal User counselor) {
        return ResponseEntity.ok(ApiResponse.success(dutyShiftService.getCurrentShift(counselor)));
    }

    @Operation(summary = "Cấu hình SLA & giờ phục vụ dùng cho đồng hồ đếm ngược trên màn hình chuyên viên")
    @GetMapping("/runtime-config")
    public ResponseEntity<ApiResponse<AdminConfigResponse>> runtimeConfig() {
        return ResponseEntity.ok(ApiResponse.success(adminConfigService.getConfig()));
    }
}
