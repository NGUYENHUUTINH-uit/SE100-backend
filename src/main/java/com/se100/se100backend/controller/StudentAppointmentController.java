package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.appointment.AppointmentResponse;
import com.se100.se100backend.dto.appointment.AvailableSlotResponse;
import com.se100.se100backend.dto.appointment.BookAppointmentRequest;
import com.se100.se100backend.dto.appointment.CancelAppointmentRequest;
import com.se100.se100backend.dto.appointment.RescheduleAppointmentRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.service.StudentAppointmentService;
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
@RequestMapping("/api/v1/students/me/appointments")
@RequiredArgsConstructor
@PreAuthorize("hasRole('STUDENT')")
@Tag(name = "Sinh viên - Lịch hẹn tham vấn", description = "US14, FR-18, FR-21: xem lịch trống, đặt lịch, hủy và đề nghị đổi lịch tham vấn (SE1-30, SE1-31)")
public class StudentAppointmentController {

    private final StudentAppointmentService appointmentService;

    @Operation(summary = "Suất còn trống (mặc định 14 ngày tới, tối đa 31 ngày), lọc theo chuyên viên nếu cần")
    @GetMapping("/available-slots")
    public ResponseEntity<ApiResponse<List<AvailableSlotResponse>>> availableSlots(
            @AuthenticationPrincipal User student,
            @RequestParam(required = false) Integer counselorId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to) {
        return ResponseEntity.ok(ApiResponse.success(appointmentService.findAvailableSlots(student, counselorId, from, to)));
    }

    @Operation(summary = "Đặt lịch tham vấn (FR-18): lịch mới ở trạng thái PENDING chờ chuyên viên xác nhận")
    @PostMapping
    public ResponseEntity<ApiResponse<AppointmentResponse>> book(@AuthenticationPrincipal User student,
                                                                 @Valid @RequestBody BookAppointmentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.<AppointmentResponse>builder()
                .code(HttpStatus.CREATED.value())
                .message("Đã gửi yêu cầu đặt lịch, vui lòng chờ chuyên viên xác nhận")
                .data(appointmentService.book(student, request))
                .build());
    }

    @Operation(summary = "Lịch hẹn của tôi: UPCOMING (mặc định) hoặc PAST")
    @GetMapping
    public ResponseEntity<ApiResponse<List<AppointmentResponse>>> myAppointments(
            @AuthenticationPrincipal User student,
            @RequestParam(defaultValue = "UPCOMING") StudentAppointmentService.Scope scope) {
        return ResponseEntity.ok(ApiResponse.success(appointmentService.listMyAppointments(student, scope)));
    }

    @Operation(summary = "Hủy lịch hẹn đã đặt (FR-21, SE1-31)")
    @PutMapping("/{appointmentId}/cancel")
    public ResponseEntity<ApiResponse<AppointmentResponse>> cancel(
            @AuthenticationPrincipal User student,
            @PathVariable Integer appointmentId,
            @Valid @RequestBody CancelAppointmentRequest request) {
        return ResponseEntity.ok(ApiResponse.<AppointmentResponse>builder()
                .code(HttpStatus.OK.value())
                .message("Đã hủy lịch hẹn thành công")
                .data(appointmentService.cancel(student, appointmentId, request))
                .build());
    }

    @Operation(summary = "Đề nghị đổi lịch hẹn (FR-21, SE1-31)")
    @PutMapping("/{appointmentId}/reschedule")
    public ResponseEntity<ApiResponse<AppointmentResponse>> requestReschedule(
            @AuthenticationPrincipal User student,
            @PathVariable Integer appointmentId,
            @Valid @RequestBody RescheduleAppointmentRequest request) {
        return ResponseEntity.ok(ApiResponse.<AppointmentResponse>builder()
                .code(HttpStatus.OK.value())
                .message("Đã gửi đề nghị đổi lịch hẹn tới chuyên viên")
                .data(appointmentService.requestReschedule(student, appointmentId, request))
                .build());
    }
}
