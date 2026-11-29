package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.appointment.CounselorAppointmentResponse;
import com.se100.se100backend.dto.appointment.RejectAppointmentRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.AppointmentStatus;
import com.se100.se100backend.service.CounselorAppointmentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/counselor/appointments")
@RequiredArgsConstructor
@PreAuthorize("hasRole('COUNSELOR')")
@Tag(name = "Chuyên viên - Quản lý lịch hẹn", description = "FR-18, FR-21, FR-22: xem danh sách, xác nhận, giữ lịch, từ chối và đánh dấu vắng mặt (SE1-32)")
public class CounselorAppointmentController {

    private final CounselorAppointmentService appointmentService;

    @Operation(summary = "Danh sách lịch hẹn của chuyên viên (lọc theo trạng thái nếu cần)")
    @GetMapping
    public ResponseEntity<ApiResponse<List<CounselorAppointmentResponse>>> listMyAppointments(
            @AuthenticationPrincipal User counselor,
            @RequestParam(required = false) AppointmentStatus status) {
        return ResponseEntity.ok(ApiResponse.success(appointmentService.listMyAppointments(counselor, status)));
    }

    @Operation(summary = "Xác nhận lịch hẹn đang chờ (PENDING -> CONFIRMED)")
    @PutMapping("/{appointmentId}/confirm")
    public ResponseEntity<ApiResponse<CounselorAppointmentResponse>> confirm(
            @AuthenticationPrincipal User counselor,
            @PathVariable Integer appointmentId) {
        return ResponseEntity.ok(ApiResponse.success(
                "Đã xác nhận lịch hẹn",
                appointmentService.confirm(counselor, appointmentId)));
    }

    @Operation(summary = "Giữ nguyên lịch cũ khi không đổi được (RESCHEDULE_REQUESTED -> CONFIRMED)")
    @PutMapping("/{appointmentId}/keep")
    public ResponseEntity<ApiResponse<CounselorAppointmentResponse>> keep(
            @AuthenticationPrincipal User counselor,
            @PathVariable Integer appointmentId) {
        return ResponseEntity.ok(ApiResponse.success(
                "Đã giữ nguyên lịch hẹn cũ",
                appointmentService.keep(counselor, appointmentId)));
    }

    @Operation(summary = "Từ chối hoặc hủy lịch hẹn kèm lý do và mở lại suất trống")
    @PutMapping("/{appointmentId}/reject")
    public ResponseEntity<ApiResponse<CounselorAppointmentResponse>> reject(
            @AuthenticationPrincipal User counselor,
            @PathVariable Integer appointmentId,
            @Valid @RequestBody RejectAppointmentRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                "Đã hủy lịch hẹn và mở lại suất trống",
                appointmentService.reject(counselor, appointmentId, request)));
    }

    @Operation(summary = "Đánh dấu sinh viên vắng mặt sau giờ hẹn (CONFIRMED -> NO_SHOW)")
    @PutMapping("/{appointmentId}/no-show")
    public ResponseEntity<ApiResponse<CounselorAppointmentResponse>> markNoShow(
            @AuthenticationPrincipal User counselor,
            @PathVariable Integer appointmentId) {
        return ResponseEntity.ok(ApiResponse.success(
                "Đã ghi nhận sinh viên vắng mặt",
                appointmentService.markNoShow(counselor, appointmentId)));
    }
}
