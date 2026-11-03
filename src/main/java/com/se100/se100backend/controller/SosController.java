package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.sos.SosResponse;
import com.se100.se100backend.dto.sos.TriggerSosRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.service.SosService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/sos")
@RequiredArgsConstructor
@PreAuthorize("hasRole('STUDENT')")
@Tag(name = "Sinh viên - Khẩn cấp SOS", description = "Kích hoạt và theo dõi tín hiệu SOS khẩn cấp")
public class SosController {

    private final SosService sosService;

    @Operation(summary = "Kích hoạt tín hiệu SOS khẩn cấp kèm tọa độ GPS (FR-30, NFR-07)")
    @PostMapping("/trigger")
    public ResponseEntity<ApiResponse<SosResponse>> trigger(
            @AuthenticationPrincipal User student,
            @Valid @RequestBody TriggerSosRequest request
    ) {
        SosResponse response = sosService.triggerSos(student, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.<SosResponse>builder()
                        .code(HttpStatus.CREATED.value())
                        .message("Kích hoạt tín hiệu SOS thành công")
                        .data(response)
                        .build());
    }

    @Operation(summary = "Lấy thông tin sự kiện SOS đang hoạt động của sinh viên")
    @GetMapping("/active")
    public ResponseEntity<ApiResponse<SosResponse>> getActive(
            @AuthenticationPrincipal User student
    ) {
        SosResponse response = sosService.getActiveSos(student);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @Operation(summary = "Gửi ghi chú bổ sung hoặc báo bấm nhầm cho sự kiện SOS đang hoạt động")
    @PostMapping("/note")
    public ResponseEntity<ApiResponse<SosResponse>> addNote(
            @AuthenticationPrincipal User student,
            @Valid @RequestBody com.se100.se100backend.dto.sos.AddSosNoteRequest request
    ) {
        SosResponse response = sosService.addNote(student, request);
        return ResponseEntity.ok(ApiResponse.<SosResponse>builder()
                .code(HttpStatus.OK.value())
                .message("Đã lưu ghi chú bổ sung thành công")
                .data(response)
                .build());
    }

    @Operation(summary = "Hủy hoặc đóng tín hiệu SOS đang hoạt động của sinh viên (bấm nhầm hoặc đã an toàn)")
    @PostMapping("/cancel")
    public ResponseEntity<ApiResponse<SosResponse>> cancelActive(
            @AuthenticationPrincipal User student
    ) {
        SosResponse response = sosService.cancelActiveSos(student);
        return ResponseEntity.ok(ApiResponse.<SosResponse>builder()
                .code(HttpStatus.OK.value())
                .message("Đã hủy cảnh báo SOS thành công")
                .data(response)
                .build());
    }
}
