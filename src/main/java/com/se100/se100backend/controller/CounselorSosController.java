package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.sos.CounselorSosResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.service.CounselorSosService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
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

    @Operation(summary = "Danh sách SOS chưa đóng (web gọi định kỳ)")
    @GetMapping
    public ResponseEntity<ApiResponse<List<CounselorSosResponse>>> list(@AuthenticationPrincipal User counselor) {
        return ResponseEntity.ok(ApiResponse.success(sosService.listActive(counselor)));
    }

    @Operation(summary = "Chi tiết sự kiện SOS")
    @GetMapping("/{requestId}")
    public ResponseEntity<ApiResponse<CounselorSosResponse>> detail(@AuthenticationPrincipal User counselor,
                                                                    @PathVariable Integer requestId) {
        return ResponseEntity.ok(ApiResponse.success(sosService.getDetail(counselor, requestId)));
    }

    @Operation(summary = "Đã tiếp nhận: khóa sự kiện cho chuyên viên này; người bấm sau nhận 409")
    @PostMapping("/{requestId}/acknowledge")
    public ResponseEntity<ApiResponse<CounselorSosResponse>> acknowledge(@AuthenticationPrincipal User counselor,
                                                                         @PathVariable Integer requestId) {
        return ResponseEntity.ok(ApiResponse.success("Đã tiếp nhận sự kiện SOS", sosService.acknowledge(counselor, requestId)));
    }
}
