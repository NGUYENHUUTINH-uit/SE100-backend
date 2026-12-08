package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.sos.*;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.service.CounselorSosService;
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
@RequestMapping("/api/v1/counselor/sos")
@RequiredArgsConstructor
@PreAuthorize("hasRole('COUNSELOR')")
@Tag(name = "Chuyên viên - SOS", description = "FR-28, FR-29: tiếp nhận SOS trên web, quá hạn thì báo dự phòng")
public class CounselorSosController {

    private final CounselorSosService sosService;

    @Operation(summary = "Danh sách SOS (mặc định chưa đóng; includeClosed=true kèm các SOS đã đóng trong 24h)")
    @GetMapping
    public ResponseEntity<ApiResponse<List<CounselorSosResponse>>> list(
            @AuthenticationPrincipal User counselor,
            @RequestParam(defaultValue = "false") boolean includeClosed) {
        return ResponseEntity.ok(ApiResponse.success(
                includeClosed ? sosService.listQueue(counselor, true) : sosService.listActive(counselor)));
    }

    @Operation(summary = "Chi tiết sự kiện SOS")
    @GetMapping("/{requestId}")
    public ResponseEntity<ApiResponse<CounselorSosResponse>> detail(
            @AuthenticationPrincipal User counselor,
            @PathVariable Integer requestId,
            @RequestParam(defaultValue = "true") boolean audit) {
        return ResponseEntity.ok(ApiResponse.success(sosService.getDetail(counselor, requestId, audit)));
    }

    @Operation(summary = "Đã tiếp nhận: khóa sự kiện cho chuyên viên này; người bấm sau nhận 409")
    @PostMapping("/{requestId}/acknowledge")
    public ResponseEntity<ApiResponse<CounselorSosResponse>> acknowledge(@AuthenticationPrincipal User counselor,
                                                                         @PathVariable Integer requestId) {
        return ResponseEntity.ok(ApiResponse.success("Đã tiếp nhận sự kiện SOS", sosService.acknowledge(counselor, requestId)));
    }

    @Operation(summary = "Chuyên viên khác đang hoạt động, để chọn người nhận bàn giao")
    @GetMapping("/handover-candidates")
    public ResponseEntity<ApiResponse<List<SosCounselorOption>>> handoverCandidates(@AuthenticationPrincipal User counselor) {
        return ResponseEntity.ok(ApiResponse.success(sosService.handoverCandidates(counselor)));
    }

    @Operation(summary = "Ghi kết quả gọi sinh viên (bắt buộc có trước khi đóng SOS)")
    @PostMapping("/{requestId}/calls")
    public ResponseEntity<ApiResponse<CounselorSosResponse>> logCall(@AuthenticationPrincipal User counselor,
                                                                     @PathVariable Integer requestId,
                                                                     @Valid @RequestBody SosCallRequest body) {
        return ResponseEntity.ok(ApiResponse.success("Đã lưu kết quả gọi", sosService.logStudentCall(counselor, requestId, body)));
    }

    @Operation(summary = "Bàn giao sự kiện cho chuyên viên khác")
    @PostMapping("/{requestId}/handover")
    public ResponseEntity<ApiResponse<CounselorSosResponse>> handover(@AuthenticationPrincipal User counselor,
                                                                      @PathVariable Integer requestId,
                                                                      @Valid @RequestBody SosHandoverRequest body) {
        return ResponseEntity.ok(ApiResponse.success("Đã bàn giao", sosService.handover(counselor, requestId, body)));
    }

    @Operation(summary = "Đánh dấu SOS bấm nhầm (không gỡ được)")
    @PostMapping("/{requestId}/false-sos")
    public ResponseEntity<ApiResponse<CounselorSosResponse>> markFalse(@AuthenticationPrincipal User counselor,
                                                                       @PathVariable Integer requestId,
                                                                       @Valid @RequestBody SosFalseRequest body) {
        return ResponseEntity.ok(ApiResponse.success("Đã đánh dấu bấm nhầm", sosService.markFalseSos(counselor, requestId, body)));
    }

    @Operation(summary = "Kết thúc sự kiện: cần kết quả xử lý và ít nhất một cuộc gọi tới sinh viên")
    @PostMapping("/{requestId}/close")
    public ResponseEntity<ApiResponse<CounselorSosResponse>> close(@AuthenticationPrincipal User counselor,
                                                                   @PathVariable Integer requestId,
                                                                   @Valid @RequestBody SosCloseRequest body) {
        return ResponseEntity.ok(ApiResponse.success("Đã kết thúc sự kiện", sosService.close(counselor, requestId, body)));
    }
}
