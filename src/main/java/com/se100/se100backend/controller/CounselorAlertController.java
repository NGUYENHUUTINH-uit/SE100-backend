package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.sos.CounselorAlertContextResponse;
import com.se100.se100backend.dto.sos.CreateCounselorAlertRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.service.CounselorAlertService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/counselor/alerts")
@RequiredArgsConstructor
@PreAuthorize("hasRole('COUNSELOR')")
@Tag(name = "Chuyên viên - Khởi tạo cảnh báo", description = "SE1-43: Chuyên viên chủ động khởi tạo cảnh báo tới người liên hệ đã ủy quyền")
public class CounselorAlertController {

    private final CounselorAlertService counselorAlertService;

    @Operation(summary = "Lấy thông tin sinh viên và người liên hệ đủ điều kiện nhận cảnh báo")
    @GetMapping("/context")
    public ResponseEntity<ApiResponse<CounselorAlertContextResponse>> getContext(
            @AuthenticationPrincipal User counselor,
            @RequestParam Integer studentId,
            @RequestParam(required = false) Integer requestId
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                counselorAlertService.getAlertContext(counselor, studentId, requestId)
        ));
    }

    @Operation(summary = "Chuyên viên chủ động gửi cảnh báo khẩn cấp")
    @PostMapping
    public ResponseEntity<ApiResponse<Map<String, Integer>>> create(
            @AuthenticationPrincipal User counselor,
            @Valid @RequestBody CreateCounselorAlertRequest request
    ) {
        Integer requestId = counselorAlertService.createManualAlert(counselor, request);
        return ResponseEntity.ok(ApiResponse.success("Đã gửi cảnh báo khẩn cấp", Map.of("requestId", requestId)));
    }
}
