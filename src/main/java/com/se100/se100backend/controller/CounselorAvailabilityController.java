package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.availability.AvailabilitySlotResponse;
import com.se100.se100backend.dto.availability.CreateAvailabilityRequest;
import com.se100.se100backend.dto.availability.ScheduleConfigResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.service.CounselorAvailabilityService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/v1/counselor/availability")
@RequiredArgsConstructor
@PreAuthorize("hasRole('COUNSELOR')")
@Tag(name = "Chuyên viên - Lịch làm việc", description = "FR-17: tạo khung giờ trống cho sinh viên đặt lịch")
public class CounselorAvailabilityController {

    private final CounselorAvailabilityService availabilityService;

    @Operation(summary = "Tạo khung giờ làm việc trong một ngày; hệ thống chia thành các suất theo thời lượng buổi (mặc định 50 phút)")
    @PostMapping
    public ResponseEntity<ApiResponse<List<AvailabilitySlotResponse>>> create(@AuthenticationPrincipal User counselor,
                                                                              @Valid @RequestBody CreateAvailabilityRequest request) {
        List<AvailabilitySlotResponse> slots = availabilityService.createSlots(counselor, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.<List<AvailabilitySlotResponse>>builder()
                .code(HttpStatus.CREATED.value())
                .message("Đã tạo " + slots.size() + " suất trống")
                .data(slots)
                .build());
    }

    @Operation(summary = "Danh sách suất của tôi (mặc định từ bây giờ tới 14 ngày tới), kèm cờ đã có người đặt")
    @GetMapping
    public ResponseEntity<ApiResponse<List<AvailabilitySlotResponse>>> list(
            @AuthenticationPrincipal User counselor,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to) {
        return ResponseEntity.ok(ApiResponse.success(availabilityService.listSlots(counselor, from, to)));
    }

    @Operation(summary = "Cấu hình thời lượng buổi tham vấn và giờ phục vụ cho màn lịch làm việc")
    @GetMapping("/config")
    public ResponseEntity<ApiResponse<ScheduleConfigResponse>> getConfig() {
        return ResponseEntity.ok(ApiResponse.success(availabilityService.getScheduleConfig()));
    }

    @Operation(summary = "Xóa suất chưa có lịch hẹn (xóa mềm)")
    @DeleteMapping("/{availabilityId}")
    public ResponseEntity<ApiResponse<Void>> delete(@AuthenticationPrincipal User counselor, @PathVariable Integer availabilityId) {
        availabilityService.deleteSlot(counselor, availabilityId);
        return ResponseEntity.ok(ApiResponse.success("Đã xóa suất trống", null));
    }
}
