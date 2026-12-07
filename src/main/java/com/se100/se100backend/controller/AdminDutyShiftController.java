package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.shift.DutyShiftViewResponse;
import com.se100.se100backend.dto.shift.UpsertDutyShiftRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.service.DutyShiftService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/shifts")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin - Lịch trực SOS", description = "US30: phân ca trực chính, dự phòng và giám sát SOS")
public class AdminDutyShiftController {

    private final DutyShiftService dutyShiftService;

    @Operation(summary = "Danh sách ca trực trong khoảng ngày [from, to] (mặc định 7 ngày từ hôm nay)")
    @GetMapping
    public ResponseEntity<ApiResponse<List<DutyShiftViewResponse>>> list(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(ApiResponse.success(dutyShiftService.listShifts(from, to)));
    }

    @Operation(summary = "Danh sách chuyên viên đang hoạt động để xếp ca trực")
    @GetMapping("/counselors")
    public ResponseEntity<ApiResponse<List<DutyShiftViewResponse.CounselorRef>>> listActiveCounselors() {
        return ResponseEntity.ok(ApiResponse.success(dutyShiftService.listActiveCounselors()));
    }

    @Operation(summary = "Tạo mới ca trực SOS")
    @PostMapping
    public ResponseEntity<ApiResponse<DutyShiftViewResponse>> create(
            @AuthenticationPrincipal User admin,
            @Valid @RequestBody UpsertDutyShiftRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Đã lưu ca trực", dutyShiftService.upsertShift(admin, request)));
    }

    @Operation(summary = "Tạo mới hoặc cập nhật ca trực SOS (có shiftId = sửa, không có = tạo mới)")
    @PutMapping
    public ResponseEntity<ApiResponse<DutyShiftViewResponse>> upsert(
            @AuthenticationPrincipal User admin,
            @Valid @RequestBody UpsertDutyShiftRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Đã lưu ca trực", dutyShiftService.upsertShift(admin, request)));
    }

    @Operation(summary = "Cập nhật ca trực theo shiftId")
    @PutMapping("/{shiftId}")
    public ResponseEntity<ApiResponse<DutyShiftViewResponse>> update(
            @AuthenticationPrincipal User admin,
            @PathVariable Integer shiftId,
            @Valid @RequestBody UpsertDutyShiftRequest request) {
        request.setShiftId(shiftId);
        return ResponseEntity.ok(ApiResponse.success("Đã cập nhật ca trực", dutyShiftService.upsertShift(admin, request)));
    }

    @Operation(summary = "Xóa ca trực chưa kết thúc và chưa gắn sự kiện SOS")
    @DeleteMapping("/{shiftId}")
    public ResponseEntity<ApiResponse<Void>> delete(
            @AuthenticationPrincipal User admin,
            @PathVariable Integer shiftId) {
        dutyShiftService.deleteShift(admin, shiftId);
        return ResponseEntity.ok(ApiResponse.success("Đã xóa ca trực", null));
    }
}
